package com.pccoe.placement.service;

import com.pccoe.placement.model.*;
import com.pccoe.placement.repo.*;
import com.pccoe.placement.security.CurrentUser;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * Coding practice and timed coding tests. Code is judged by the separate runner service: sample tests are shown to
 * students, hidden tests only report pass/fail. In a timed test the server's clock decides; each problem scores
 * 0–100 by the share of tests the best submission passed.
 */
@Service
public class CodingService {
    public static final List<String> LANGUAGES = List.of("python", "c", "cpp", "java");
    static final int MAX_CODE = 64 * 1024;
    static final Duration GRACE = Duration.ofSeconds(5);

    public record CodeRequest(String language, String code, String input, Long attemptId) {}

    private final CodingProblemRepository problems;
    private final CodingSubmissionRepository submissions;
    private final CodingTestRepository tests;
    private final CodingAttemptRepository attempts;
    private final StudentRepository students;
    private final CodeRunnerClient runner;
    private final CurrentUser current;
    private final AuditService audit;
    private final Map<Long, LocalDateTime> lastRun = new ConcurrentHashMap<>();
    Clock clock = Clock.system(ZoneId.of("Asia/Kolkata"));

    public CodingService(CodingProblemRepository problems, CodingSubmissionRepository submissions, CodingTestRepository tests,
                         CodingAttemptRepository attempts, StudentRepository students, CodeRunnerClient runner,
                         CurrentUser current, AuditService audit) {
        this.problems = problems;
        this.submissions = submissions;
        this.tests = tests;
        this.attempts = attempts;
        this.students = students;
        this.runner = runner;
        this.current = current;
        this.audit = audit;
    }

    private LocalDateTime now() { return LocalDateTime.now(clock); }
    public boolean runnerConfigured() { return runner.configured(); }

    // ------------------------------------------------------------------ student: practice

    public Map<String, Object> overview(Student s) {
        Map<Long, List<CodingSubmission>> mine = submissions.findByStudentIdOrderByCreatedAtDesc(s.getId()).stream()
                .collect(Collectors.groupingBy(CodingSubmission::getProblemId));
        List<Map<String, Object>> list = new ArrayList<>();
        for (CodingProblem p : problems.findAllByOrderByCreatedAtDesc()) {
            if (!p.isPublished() || p.isTestOnly()) continue;
            List<CodingSubmission> subs = mine.getOrDefault(p.getId(), List.of());
            Map<String, Object> m = card(p);
            m.put("solved", subs.stream().anyMatch(x -> "ACCEPTED".equals(x.getVerdict())));
            m.put("tried", !subs.isEmpty());
            list.add(m);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("runner", runner.configured());
        out.put("languages", LANGUAGES);
        out.put("problems", list);
        out.put("tests", testsFor(s));
        return out;
    }

    private static Map<String, Object> card(CodingProblem p) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", p.getId());
        m.put("title", p.getTitle());
        m.put("difficulty", p.getDifficulty());
        m.put("tags", p.getTags());
        return m;
    }

    /** A problem as a student sees it: statement and samples only. */
    public Map<String, Object> problemForStudent(Student s, Long id, Long attemptId) {
        CodingProblem p = visible(s, id, attemptId);
        Map<String, Object> m = card(p);
        m.put("statement", p.getStatement());
        m.put("inputFormat", p.getInputFormat());
        m.put("outputFormat", p.getOutputFormat());
        m.put("constraints", p.getConstraintsText());
        m.put("samples", p.getSamples());
        m.put("hiddenCount", p.hiddenTests().size());
        m.put("timeLimitMs", p.getTimeLimitMs());
        m.put("languages", LANGUAGES);
        m.put("runner", runner.configured());
        m.put("history", submissions.findTop20ByStudentIdAndProblemIdOrderByCreatedAtDesc(s.getId(), id).stream()
                .filter(x -> Objects.equals(x.getAttemptId(), attemptId)).toList());
        return m;
    }

    /** Published practice problems, or the problems of the student's running test attempt. */
    private CodingProblem visible(Student s, Long id, Long attemptId) {
        CodingProblem p = problems.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (attemptId != null) {
            CodingAttempt a = ownAttempt(s, attemptId);
            CodingTest t = tests.findById(a.getTestId()).orElseThrow();
            if (!t.problemIdList().contains(id)) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
            return p;
        }
        if (!p.isPublished() || p.isTestOnly()) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return p;
    }

    /** Runs the code on the sample tests (or on the student's own input). Nothing is saved. */
    public Map<String, Object> run(Student s, Long problemId, CodeRequest req) {
        CodingProblem p = visible(s, problemId, req.attemptId());
        check(req);
        throttle(s);
        List<Map<String, String>> t = new ArrayList<>();
        if (req.input() != null) t.add(Map.of("input", req.input()));
        else for (Map<String, String> x : p.getSamples()) t.add(Map.of("input", x.getOrDefault("input", ""), "expected", x.getOrDefault("output", "")));
        if (t.isEmpty()) t.add(Map.of("input", ""));
        return runner.run(req.language(), req.code(), t, p.getTimeLimitMs());
    }

    /** Judges the code on every test (samples + hidden) and saves the result. */
    @Transactional
    public Map<String, Object> submit(Student s, Long problemId, CodeRequest req) {
        CodingProblem p = visible(s, problemId, req.attemptId());
        check(req);
        if (req.attemptId() != null) {
            CodingAttempt a = ownAttempt(s, req.attemptId());
            if (a.getFinishedAt() != null || now().isAfter(a.getDeadline().plus(GRACE)))
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Time is up for this test. Your earlier submissions count.");
        }
        throttle(s);
        List<Map<String, String>> all = new ArrayList<>();
        int samples = p.getSamples().size();
        for (Map<String, String> x : p.getSamples()) all.add(Map.of("input", x.getOrDefault("input", ""), "expected", x.getOrDefault("output", "")));
        for (Map<String, String> x : p.hiddenTests()) all.add(Map.of("input", x.getOrDefault("input", ""), "expected", x.getOrDefault("output", "")));
        if (all.isEmpty()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "This problem has no tests yet");
        Map<String, Object> r = runner.run(req.language(), req.code(), all, p.getTimeLimitMs());

        @SuppressWarnings("unchecked") Map<String, Object> compile = (Map<String, Object>) r.get("compile");
        @SuppressWarnings("unchecked") List<Map<String, Object>> results = (List<Map<String, Object>>) r.getOrDefault("results", List.of());
        CodingSubmission sub = new CodingSubmission();
        sub.setProblemId(problemId);
        sub.setStudentId(s.getId());
        sub.setAttemptId(req.attemptId());
        sub.setLanguage(req.language());
        sub.setCode(req.code());
        sub.setTotal(all.size());
        List<Map<String, Object>> shown = new ArrayList<>();
        if (compile == null || !Boolean.TRUE.equals(compile.get("ok"))) {
            sub.setVerdict("COMPILE_ERROR");
        } else {
            int passed = 0, ms = 0;
            String firstFail = null;
            for (int i = 0; i < results.size(); i++) {
                Map<String, Object> x = results.get(i);
                boolean ok = Boolean.TRUE.equals(x.get("passed"));
                if (ok) passed++; else if (firstFail == null) firstFail = String.valueOf(x.get("status"));
                ms = Math.max(ms, ((Number) x.getOrDefault("timeMs", 0)).intValue());
                Map<String, Object> v = new LinkedHashMap<>();
                v.put("name", i < samples ? "Sample " + (i + 1) : "Hidden test " + (i - samples + 1));
                v.put("status", ok ? "PASSED" : x.get("status"));
                v.put("timeMs", x.get("timeMs"));
                if (i < samples) {   // only sample details are shown; hidden tests stay hidden
                    v.put("stdout", x.get("stdout"));
                    v.put("stderr", x.get("stderr"));
                }
                shown.add(v);
            }
            sub.setPassed(passed);
            sub.setTimeMs(ms);
            sub.setVerdict(passed == all.size() ? "ACCEPTED" : firstFail);
        }
        submissions.save(sub);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("submission", sub);
        out.put("compileOutput", compile == null ? null : compile.get("output"));
        out.put("tests", shown);
        if (req.attemptId() != null) out.put("attempt", attemptView(ownAttempt(s, req.attemptId())));
        return out;
    }

    private void check(CodeRequest r) {
        if (r == null || r.language() == null || !LANGUAGES.contains(r.language())) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose C, C++, Java or Python");
        if (r.code() == null || r.code().isBlank()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Write some code first");
        if (r.code().length() > MAX_CODE) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Code is longer than 64 KB");
        if (r.input() != null && r.input().length() > 100_000) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Custom input is too long");
    }

    /** At most one run every 3 seconds and 150 runs an hour per student (the runner is shared by everyone). */
    private void throttle(Student s) {
        LocalDateTime t = now();
        boolean[] tooSoon = {false};
        lastRun.compute(s.getId(), (k, prev) -> {   // a refused click doesn't restart the wait
            if (prev != null && Duration.between(prev, t).toMillis() < 3000) { tooSoon[0] = true; return prev; }
            return t;
        });
        if (tooSoon[0]) throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Please wait a few seconds between runs");
        if (submissions.countByStudentIdAndCreatedAtAfter(s.getId(), t.minusHours(1)) >= 150)
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Hourly limit reached. Try again later.");
    }

    // ------------------------------------------------------------------ student: timed tests

    private List<Map<String, Object>> testsFor(Student s) {
        Map<Long, CodingAttempt> mine = attempts.findByStudentId(s.getId()).stream().collect(Collectors.toMap(CodingAttempt::getTestId, a -> a));
        List<Map<String, Object>> out = new ArrayList<>();
        LocalDateTime n = now();
        for (CodingTest t : tests.findAllByOrderByOpensAtDesc()) {
            if (!t.isPublished() || !t.appliesTo(s)) continue;
            CodingAttempt a = mine.get(t.getId());
            if (a == null && n.isAfter(t.getClosesAt())) continue;
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("test", t);
            m.put("state", a != null ? (a.getFinishedAt() != null || n.isAfter(a.getDeadline()) ? "DONE" : "IN_PROGRESS")
                    : n.isBefore(t.getOpensAt()) ? "UPCOMING" : "OPEN");
            if (a != null) { m.put("attemptId", a.getId()); m.put("score", score(a, t)); }
            m.put("maxScore", 100 * t.problemIdList().size());
            out.add(m);
        }
        return out;
    }

    @Transactional
    public Map<String, Object> start(Student s, Long testId) {
        CodingTest t = tests.findById(testId).filter(CodingTest::isPublished).filter(x -> x.appliesTo(s))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        var existing = attempts.findByTestIdAndStudentId(testId, s.getId());
        if (existing.isPresent()) return attemptView(existing.get());
        LocalDateTime n = now();
        if (n.isBefore(t.getOpensAt())) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "This test hasn't opened yet");
        if (n.isAfter(t.getClosesAt())) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "This test has closed");
        CodingAttempt a = new CodingAttempt();
        a.setTestId(testId);
        a.setStudentId(s.getId());
        a.setStartedAt(n);
        LocalDateTime end = n.plusMinutes(t.getDurationMinutes());
        a.setDeadline(end.isAfter(t.getClosesAt()) ? t.getClosesAt() : end);
        attempts.save(a);
        return attemptView(a);
    }

    public Map<String, Object> attempt(Student s, Long attemptId) { return attemptView(ownAttempt(s, attemptId)); }

    @Transactional
    public Map<String, Object> finish(Student s, Long attemptId) {
        CodingAttempt a = ownAttempt(s, attemptId);
        if (a.getFinishedAt() == null) { a.setFinishedAt(now()); attempts.save(a); }
        return attemptView(a);
    }

    private CodingAttempt ownAttempt(Student s, Long attemptId) {
        return attempts.findById(attemptId).filter(a -> a.getStudentId().equals(s.getId()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    private Map<String, Object> attemptView(CodingAttempt a) {
        CodingTest t = tests.findById(a.getTestId()).orElseThrow();
        LocalDateTime n = now();
        boolean open = a.getFinishedAt() == null && n.isBefore(a.getDeadline());
        Map<Long, Integer> best = bestPoints(submissions.findByAttemptId(a.getId()));
        List<Map<String, Object>> ps = new ArrayList<>();
        for (Long pid : t.problemIdList())
            problems.findById(pid).ifPresent(p -> { Map<String, Object> m = card(p); m.put("points", best.getOrDefault(pid, 0)); ps.add(m); });
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("attemptId", a.getId());
        m.put("test", t);
        m.put("open", open);
        m.put("secondsLeft", open ? Math.max(0, Duration.between(n, a.getDeadline()).toSeconds()) : 0);
        m.put("deadline", a.getDeadline());
        m.put("problems", ps);
        m.put("score", ps.stream().mapToInt(x -> (Integer) x.get("points")).sum());
        m.put("maxScore", 100 * ps.size());
        return m;
    }

    /** Best share of passed tests per problem, as points out of 100. */
    static Map<Long, Integer> bestPoints(List<CodingSubmission> subs) {
        Map<Long, Integer> best = new HashMap<>();
        for (CodingSubmission x : subs)
            if (x.getTotal() > 0) best.merge(x.getProblemId(), (int) Math.floor(100.0 * x.getPassed() / x.getTotal()), Math::max);
        return best;
    }

    private int score(CodingAttempt a, CodingTest t) {
        Map<Long, Integer> b = bestPoints(submissions.findByAttemptId(a.getId()));
        return t.problemIdList().stream().mapToInt(id -> b.getOrDefault(id, 0)).sum();
    }

    // ------------------------------------------------------------------ placement cell

    public record ProblemInput(String title, String difficulty, String statement, String inputFormat, String outputFormat,
                               String constraints, String tags, Integer timeLimitMs, List<Map<String, String>> samples,
                               List<Map<String, String>> hidden, Boolean published, Boolean testOnly) {}

    public List<Map<String, Object>> adminProblems() {
        List<Map<String, Object>> out = new ArrayList<>();
        Map<Long, Long> tries = submissions.findAll().stream().collect(Collectors.groupingBy(CodingSubmission::getProblemId, Collectors.counting()));
        for (CodingProblem p : problems.findAllByOrderByCreatedAtDesc()) {
            Map<String, Object> m = card(p);
            m.put("published", p.isPublished());
            m.put("testOnly", p.isTestOnly());
            m.put("samples", p.getSamples().size());
            m.put("hidden", p.hiddenTests().size());
            m.put("submissions", tries.getOrDefault(p.getId(), 0L));
            out.add(m);
        }
        return out;
    }

    /** Full problem for editing, including the hidden tests. */
    public Map<String, Object> adminProblem(Long id) {
        CodingProblem p = problems.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        Map<String, Object> m = card(p);
        m.put("statement", p.getStatement());
        m.put("inputFormat", p.getInputFormat());
        m.put("outputFormat", p.getOutputFormat());
        m.put("constraints", p.getConstraintsText());
        m.put("timeLimitMs", p.getTimeLimitMs());
        m.put("samples", p.getSamples());
        m.put("hidden", p.hiddenTests());
        m.put("published", p.isPublished());
        m.put("testOnly", p.isTestOnly());
        return m;
    }

    @Transactional
    public Map<String, Object> saveProblem(Long id, ProblemInput in) {
        CodingProblem p = id == null ? new CodingProblem() : problems.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (in.title() == null || in.title().isBlank()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Give the problem a title");
        if (in.statement() == null || in.statement().isBlank()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Write the problem statement");
        List<Map<String, String>> samples = cleanTests(in.samples(), true), hidden = cleanTests(in.hidden(), false);
        if (samples.isEmpty()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Add at least one sample test");
        if (samples.size() + hidden.size() > 50) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "At most 50 tests per problem");
        p.setTitle(in.title().trim().length() > 150 ? in.title().trim().substring(0, 150) : in.title().trim());
        p.setDifficulty(in.difficulty() != null && CodingProblem.DIFFICULTIES.contains(in.difficulty()) ? in.difficulty() : "EASY");
        p.setStatement(in.statement());
        p.setInputFormat(in.inputFormat());
        p.setOutputFormat(in.outputFormat());
        p.setConstraintsText(in.constraints());
        p.setTags(in.tags());
        p.setTimeLimitMs(in.timeLimitMs() == null ? 2000 : Math.max(500, Math.min(10000, in.timeLimitMs())));
        p.setSamples(samples);
        p.setHidden(hidden);
        p.setPublished(Boolean.TRUE.equals(in.published()));
        p.setTestOnly(Boolean.TRUE.equals(in.testOnly()));
        p.setUpdatedAt(now());
        if (id == null) p.setCreatedBy(current.username());
        problems.save(p);
        audit.log(id == null ? "CODING_PROBLEM_CREATED" : "CODING_PROBLEM_UPDATED", p.getTitle());
        return adminProblem(p.getId());
    }

    private static List<Map<String, String>> cleanTests(List<Map<String, String>> in, boolean withExplanation) {
        List<Map<String, String>> out = new ArrayList<>();
        if (in == null) return out;
        for (Map<String, String> t : in) {
            String input = t.getOrDefault("input", ""), output = t.getOrDefault("output", "");
            if ((input == null || input.isBlank()) && (output == null || output.isBlank())) continue;
            if ((input != null && input.length() > 200_000) || (output != null && output.length() > 200_000))
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Each test's input and output must be under 200 KB");
            Map<String, String> m = new LinkedHashMap<>();
            m.put("input", input == null ? "" : input);
            m.put("output", output == null ? "" : output);
            if (withExplanation && t.get("explanation") != null && !t.get("explanation").isBlank()) m.put("explanation", t.get("explanation"));
            out.add(m);
        }
        return out;
    }

    /** Runs a reference solution against every test (hidden included) without saving anything: checks the tests are right. */
    public Map<String, Object> checkSolution(Long id, CodeRequest req) {
        CodingProblem p = problems.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        check(req);
        List<Map<String, String>> all = new ArrayList<>();
        for (Map<String, String> x : p.getSamples()) all.add(Map.of("input", x.get("input"), "expected", x.get("output")));
        for (Map<String, String> x : p.hiddenTests()) all.add(Map.of("input", x.get("input"), "expected", x.get("output")));
        return runner.run(req.language(), req.code(), all, p.getTimeLimitMs());
    }

    public record TestInput(String title, String instructions, List<Long> problemIds, Integer durationMinutes,
                            LocalDateTime opensAt, LocalDateTime closesAt, List<String> departments, Integer passoutYear, Boolean published) {}

    public List<Map<String, Object>> adminTests() {
        List<Map<String, Object>> out = new ArrayList<>();
        for (CodingTest t : tests.findAllByOrderByOpensAtDesc()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("test", t);
            m.put("attempts", attempts.findByTestId(t.getId()).size());
            out.add(m);
        }
        return out;
    }

    @Transactional
    public CodingTest saveTest(Long id, TestInput in) {
        CodingTest t = id == null ? new CodingTest() : tests.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (in.title() == null || in.title().isBlank()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Give the test a title");
        if (in.problemIds() == null || in.problemIds().isEmpty()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Pick at least one problem");
        for (Long pid : in.problemIds()) if (!problems.existsById(pid)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown problem " + pid);
        if (in.opensAt() == null || in.closesAt() == null || !in.closesAt().isAfter(in.opensAt()))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The test must close after it opens");
        int d = in.durationMinutes() == null ? 60 : in.durationMinutes();
        if (d < 5 || d > 300) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Duration must be 5 to 300 minutes");
        t.setTitle(in.title().trim());
        t.setInstructions(in.instructions());
        t.setProblemIds(in.problemIds().stream().distinct().map(String::valueOf).toList());
        t.setDurationMinutes(d);
        t.setOpensAt(in.opensAt());
        t.setClosesAt(in.closesAt());
        t.setDepartments(in.departments() == null ? List.of() : in.departments());
        t.setPassoutYear(in.passoutYear());
        t.setPublished(Boolean.TRUE.equals(in.published()));
        if (id == null) t.setCreatedBy(current.username());
        tests.save(t);
        audit.log(id == null ? "CODING_TEST_CREATED" : "CODING_TEST_UPDATED", t.getTitle());
        return t;
    }

    /** Scores of everyone who started the test, best first. */
    public Map<String, Object> results(Long testId) {
        CodingTest t = tests.findById(testId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        List<CodingAttempt> as = attempts.findByTestId(testId);
        Map<Long, List<CodingSubmission>> subs = submissions.findByAttemptIdIn(as.stream().map(CodingAttempt::getId).toList())
                .stream().collect(Collectors.groupingBy(CodingSubmission::getAttemptId));
        List<Long> pids = t.problemIdList();
        Map<Long, String> titles = new HashMap<>();
        problems.findAllById(pids).forEach(p -> titles.put(p.getId(), p.getTitle()));
        List<Map<String, Object>> rows = new ArrayList<>();
        for (CodingAttempt a : as) {
            Student s = students.findById(a.getStudentId()).orElse(null);
            if (s == null) continue;
            List<CodingSubmission> mine = subs.getOrDefault(a.getId(), List.of());
            Map<Long, Integer> best = bestPoints(mine);
            Map<String, Object> r = new LinkedHashMap<>();
            r.put("prn", s.getPrn());
            r.put("name", s.getName());
            r.put("department", s.getDepartment());
            List<Integer> points = pids.stream().map(id -> best.getOrDefault(id, 0)).toList();
            r.put("points", points);
            // the submission behind each problem's points (latest among the best), so the cell can open the code
            Map<Long, CodingSubmission> bestSub = new HashMap<>();
            for (CodingSubmission x : mine) {
                if (x.getTotal() <= 0) continue;
                CodingSubmission b = bestSub.get(x.getProblemId());
                int px = (int) Math.floor(100.0 * x.getPassed() / x.getTotal());
                if (b == null || px > Math.floor(100.0 * b.getPassed() / b.getTotal()) || (px == Math.floor(100.0 * b.getPassed() / b.getTotal()) && x.getCreatedAt().isAfter(b.getCreatedAt()))) bestSub.put(x.getProblemId(), x);
            }
            r.put("submissionIds", pids.stream().map(id -> bestSub.containsKey(id) ? bestSub.get(id).getId() : null).toList());
            r.put("score", points.stream().mapToInt(Integer::intValue).sum());
            r.put("submissions", mine.size());
            r.put("startedAt", a.getStartedAt());
            r.put("finishedAt", a.getFinishedAt() != null ? a.getFinishedAt() : now().isAfter(a.getDeadline()) ? a.getDeadline() : null);
            rows.add(r);
        }
        rows.sort(Comparator.comparing((Map<String, Object> r) -> -(Integer) r.get("score")).thenComparing(r -> String.valueOf(r.get("startedAt"))));
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("test", t);
        m.put("problems", pids.stream().map(id -> titles.getOrDefault(id, "#" + id)).toList());
        m.put("rows", rows);
        return m;
    }

    /** A submission's code, for the placement cell (e.g. to check for copying). */
    public Map<String, Object> submissionCode(Long id) {
        CodingSubmission s = submissions.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        return Map.of("submission", s, "code", s.getCode());
    }
}
