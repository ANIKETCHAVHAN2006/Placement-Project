package com.pccoe.placement.service;

import com.pccoe.placement.model.*;
import com.pccoe.placement.repo.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.*;

/** Preparation hub: study material and previous papers, timed mock tests, and seniors' interview experiences (TPO-approved). */
@Service
public class PrepService {
    static final Set<String> KINDS = Set.of("PAPER", "NOTES", "LINK", "VIDEO");
    static final Set<String> DIFFICULTY = Set.of("EASY", "MEDIUM", "HARD");
    static final Set<String> OUTCOME = Set.of("SELECTED", "NOT_SELECTED", "WAITING");
    static final int GRACE_SECONDS = 60;

    private final PrepResourceRepository resources;
    private final MockTestRepository tests;
    private final MockAttemptRepository attempts;
    private final InterviewExperienceRepository experiences;
    private final CompanyRepository companies;
    private final StorageService storage;
    private final NotificationService notifications;
    private final StudentRepository students;
    private final AuditService audit;

    public PrepService(PrepResourceRepository resources, MockTestRepository tests, MockAttemptRepository attempts, InterviewExperienceRepository experiences,
                       CompanyRepository companies, StorageService storage, NotificationService notifications, StudentRepository students, AuditService audit) {
        this.resources = resources;
        this.tests = tests;
        this.attempts = attempts;
        this.experiences = experiences;
        this.companies = companies;
        this.storage = storage;
        this.notifications = notifications;
        this.students = students;
        this.audit = audit;
    }

    // ------------------------------------------------------------------ student view

    public Map<String, Object> hub(Student s) {
        Map<Long, List<MockAttempt>> mine = new HashMap<>();
        for (MockAttempt a : attempts.findByStudentIdOrderByStartedAtDesc(s.getId())) mine.computeIfAbsent(a.getTestId(), k -> new ArrayList<>()).add(a);
        List<Map<String, Object>> testList = new ArrayList<>();
        for (MockTest t : tests.findByPublishedTrueOrderByCreatedAtDesc()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("test", t);
            List<MockAttempt> as = mine.getOrDefault(t.getId(), List.of());
            m.put("attempts", as.stream().filter(a -> a.getSubmittedAt() != null).count());
            m.put("best", as.stream().map(MockAttempt::getScore).filter(Objects::nonNull).max(Integer::compare).orElse(null));
            testList.add(m);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("resources", resources.findAllByOrderByCreatedAtDesc());
        out.put("tests", testList);
        out.put("experiences", experiences.findByStatusOrderByCreatedAtDesc("APPROVED").stream().map(PrepService::publicView).toList());
        out.put("myExperiences", experiences.findByStudentIdOrderByCreatedAtDesc(s.getId()));
        return out;
    }

    static Map<String, Object> publicView(InterviewExperience e) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", e.getId());
        m.put("author", e.isAnonymous() ? "A PCCOE senior" : e.getAuthorName());
        m.put("department", e.getAuthorDepartment());
        m.put("companyName", e.getCompanyName());
        m.put("companyId", e.getCompanyId());
        m.put("role", e.getRole());
        m.put("year", e.getYear());
        m.put("difficulty", e.getDifficulty());
        m.put("outcome", e.getOutcome());
        m.put("rounds", e.getRounds());
        m.put("experience", e.getExperience());
        m.put("tips", e.getTips());
        m.put("createdAt", e.getCreatedAt());
        return m;
    }

    public PrepResource resource(Long id) {
        return resources.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    public byte[] file(PrepResource r) {
        if (r.getStorageKey() == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "No file");
        return storage.readPrivate(r.getStorageKey());
    }

    // ------------------------------------------------------------------ mock tests

    /** Starts (or resumes) an attempt. Questions go out without answers; the clock runs on the server. */
    @Transactional
    public Map<String, Object> start(Student s, Long testId) {
        MockTest t = tests.findById(testId).filter(MockTest::isPublished).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        MockAttempt a = attempts.findByStudentIdOrderByStartedAtDesc(s.getId()).stream()
                .filter(x -> x.getTestId().equals(testId) && x.getSubmittedAt() == null && x.getEndsAt().plusSeconds(GRACE_SECONDS).isAfter(LocalDateTime.now()))
                .findFirst().orElseGet(() -> {
                    MockAttempt n = new MockAttempt();
                    n.setTestId(testId);
                    n.setStudentId(s.getId());
                    n.setStartedAt(LocalDateTime.now());
                    n.setEndsAt(LocalDateTime.now().plusMinutes(t.getDurationMinutes()));
                    n.setTotal(t.getQuestionCount());
                    return attempts.save(n);
                });
        List<Map<String, Object>> qs = new ArrayList<>();
        for (Map<String, String> q : t.getQuestions()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", q.get("id"));
            m.put("text", q.get("text"));
            List<String> opts = new ArrayList<>();
            for (int i = 0; i < 6; i++) if (q.get("o" + i) != null) opts.add(q.get("o" + i));
            m.put("options", opts);
            qs.add(m);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("attemptId", a.getId());
        out.put("test", t);
        out.put("questions", qs);
        out.put("endsAt", a.getEndsAt());
        out.put("answers", a.getAnswers());
        return out;
    }

    /** Saves progress without submitting (so a refresh doesn't lose answers). */
    @Transactional
    public void saveProgress(Student s, Long attemptId, Map<String, String> answers) {
        MockAttempt a = ownOpen(s, attemptId);
        if (a.getEndsAt().plusSeconds(GRACE_SECONDS).isBefore(LocalDateTime.now())) return;
        a.setAnswers(cleanAnswers(answers));
        attempts.save(a);
    }

    @Transactional
    public Map<String, Object> submit(Student s, Long attemptId, Map<String, String> answers) {
        MockAttempt a = ownOpen(s, attemptId);
        MockTest t = tests.findById(a.getTestId()).orElseThrow();
        boolean late = a.getEndsAt().plusSeconds(GRACE_SECONDS).isBefore(LocalDateTime.now());
        // After the time is up, only answers saved before the deadline count.
        Map<String, String> final_ = late ? a.getAnswers() : cleanAnswers(answers);
        int score = 0;
        List<Map<String, Object>> review = new ArrayList<>();
        for (Map<String, String> q : t.getQuestions()) {
            String given = final_.get(q.get("id"));
            boolean right = given != null && given.equals(q.get("answer"));
            if (right) score++;
            Map<String, Object> r = new LinkedHashMap<>();
            r.put("id", q.get("id"));
            r.put("given", given);
            r.put("answer", q.get("answer"));
            r.put("correct", right);
            r.put("explanation", q.get("explanation"));
            review.add(r);
        }
        a.setAnswers(final_);
        a.setScore(score);
        a.setTotal(t.getQuestionCount());
        a.setSubmittedAt(LocalDateTime.now());
        a.setLate(late);
        attempts.save(a);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("score", score);
        out.put("total", t.getQuestionCount());
        out.put("late", late);
        out.put("review", review);
        return out;
    }

    private MockAttempt ownOpen(Student s, Long attemptId) {
        MockAttempt a = attempts.findById(attemptId).filter(x -> x.getStudentId().equals(s.getId()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (a.getSubmittedAt() != null) throw new ResponseStatusException(HttpStatus.CONFLICT, "This attempt was already submitted");
        return a;
    }

    private static Map<String, String> cleanAnswers(Map<String, String> in) {
        Map<String, String> out = new LinkedHashMap<>();
        if (in != null) in.forEach((k, v) -> { if (k != null && v != null && k.length() <= 40 && v.matches("\\d")) out.put(k, v); });
        return out;
    }

    // ------------------------------------------------------------------ experiences

    public record ExperienceInput(String companyName, String role, String year, String difficulty, String outcome, String rounds,
                                  String experience, String tips, boolean anonymous) {}

    @Transactional
    public InterviewExperience submitExperience(Student s, ExperienceInput in) {
        if (blank(in.companyName()) || blank(in.role())) throw bad("Company and role are required");
        if (in.experience() == null || in.experience().trim().length() < 80) throw bad("Write at least a few lines about the process (80+ characters)");
        if (experiences.findByStudentIdOrderByCreatedAtDesc(s.getId()).stream().filter(e -> e.getStatus().equals("PENDING")).count() >= 3)
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "You have 3 experiences waiting for review already");
        InterviewExperience e = new InterviewExperience();
        e.setStudentId(s.getId());
        e.setAuthorName(s.getName());
        e.setAuthorDepartment(s.getDepartment());
        e.setAnonymous(in.anonymous());
        e.setCompanyName(clip(in.companyName(), 120));
        companies.findByNameIgnoreCase(e.getCompanyName()).ifPresent(c -> e.setCompanyId(c.getId()));
        e.setRole(clip(in.role(), 120));
        e.setYear(clip(in.year(), 10));
        e.setDifficulty(DIFFICULTY.contains(in.difficulty()) ? in.difficulty() : "MEDIUM");
        e.setOutcome(OUTCOME.contains(in.outcome()) ? in.outcome() : "WAITING");
        e.setRounds(clip(in.rounds(), 2000));
        e.setExperience(clip(in.experience(), 6000));
        e.setTips(clip(in.tips(), 2000));
        return experiences.save(e);
    }

    @Transactional
    public InterviewExperience review(Long id, boolean approve, String note, String by) {
        InterviewExperience e = experiences.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (!approve && blank(note)) throw bad("Tell the student why it wasn't approved");
        e.setStatus(approve ? "APPROVED" : "REJECTED");
        e.setReviewNote(clip(note, 1000));
        e.setReviewedBy(by);
        e.setReviewedAt(LocalDateTime.now());
        experiences.save(e);
        students.findById(e.getStudentId()).ifPresent(st -> notifications.notify(st, Enums.NotificationType.ANNOUNCEMENT,
                approve ? "Your interview experience is published" : "Your interview experience needs changes",
                approve ? "Thanks for helping juniors prepare for " + e.getCompanyName() + "." : "Note from the placement cell: " + note, "/prep?tab=experiences"));
        audit.logAs(by, approve ? "EXPERIENCE_APPROVED" : "EXPERIENCE_REJECTED", e.getCompanyName() + " #" + id);
        return e;
    }

    public List<InterviewExperience> allExperiences() { return experiences.findAllByOrderByCreatedAtDesc(); }

    // ------------------------------------------------------------------ admin: resources and tests

    @Transactional
    public PrepResource addResource(String title, String kind, String companyName, String description, String link, String year, MultipartFile file, String by) {
        if (blank(title)) throw bad("Title is required");
        if (!blank(link) && !link.trim().matches("(?i)https://\\S+")) throw bad("Links must start with https://");
        if (blank(link) && (file == null || file.isEmpty())) throw bad("Add a file or a link");
        PrepResource r = new PrepResource();
        r.setTitle(clip(title, 200));
        r.setKind(KINDS.contains(kind) ? kind : "NOTES");
        r.setCompanyName(blank(companyName) ? null : clip(companyName, 120));
        if (r.getCompanyName() != null) companies.findByNameIgnoreCase(r.getCompanyName()).ifPresent(c -> r.setCompanyId(c.getId()));
        r.setDescription(clip(description, 1500));
        r.setLink(blank(link) ? null : link.trim());
        r.setYear(clip(year, 10));
        if (file != null && !file.isEmpty()) {
            r.setStorageKey(storage.storePrivate(file));
            r.setFileName(file.getOriginalFilename() == null ? "file" : file.getOriginalFilename().replaceAll("[^A-Za-z0-9._ -]", "_"));
            r.setContentType(file.getContentType());
        }
        r.setCreatedBy(by);
        audit.logAs(by, "PREP_RESOURCE_ADDED", r.getTitle());
        return resources.save(r);
    }

    @Transactional
    public void deleteResource(Long id, String by) {
        PrepResource r = resource(id);
        if (r.getStorageKey() != null) storage.deletePrivate(r.getStorageKey());
        resources.delete(r);
        audit.logAs(by, "PREP_RESOURCE_DELETED", r.getTitle());
    }

    public List<PrepResource> allResources() { return resources.findAllByOrderByCreatedAtDesc(); }

    public List<MockTest> allTests() { return tests.findAllByOrderByCreatedAtDesc(); }

    public Map<String, Object> testForAdmin(Long id) {
        MockTest t = tests.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        List<MockAttempt> as = attempts.findByTestId(id).stream().filter(a -> a.getScore() != null).toList();
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("test", t);
        m.put("questions", t.getQuestions());
        m.put("attempts", as.size());
        m.put("averageScore", as.isEmpty() ? null : Math.round(as.stream().mapToInt(MockAttempt::getScore).average().orElse(0) * 10) / 10.0);
        return m;
    }

    public record TestInput(String title, String companyName, String instructions, int durationMinutes, boolean published, List<Map<String, String>> questions) {}

    @Transactional
    public MockTest saveTest(Long id, TestInput in, String by) {
        MockTest t = id == null ? new MockTest() : tests.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (blank(in.title())) throw bad("Title is required");
        if (in.durationMinutes() < 1 || in.durationMinutes() > 180) throw bad("Duration must be 1 to 180 minutes");
        List<Map<String, String>> qs = new ArrayList<>();
        int n = 0;
        for (Map<String, String> q : in.questions() == null ? List.<Map<String, String>>of() : in.questions()) {
            n++;
            if (blank(q.get("text"))) throw bad("Question " + n + " has no text");
            Map<String, String> c = new LinkedHashMap<>();
            c.put("id", q.get("id") != null && q.get("id").matches("[A-Za-z0-9_-]{1,40}") ? q.get("id") : "q" + UUID.randomUUID().toString().substring(0, 8));
            c.put("text", clip(q.get("text"), 2000));
            int opts = 0;
            for (int i = 0; i < 6; i++) if (!blank(q.get("o" + i))) c.put("o" + opts++, clip(q.get("o" + i), 500));
            if (opts < 2) throw bad("Question " + n + " needs at least two options");
            String ans = q.get("answer");
            if (ans == null || !ans.matches("\\d") || Integer.parseInt(ans) >= opts) throw bad("Pick the correct option for question " + n);
            c.put("answer", ans);
            if (!blank(q.get("explanation"))) c.put("explanation", clip(q.get("explanation"), 1000));
            qs.add(c);
        }
        if (in.published() && qs.isEmpty()) throw bad("Add questions before publishing");
        if (qs.size() > 100) throw bad("At most 100 questions");
        t.setTitle(clip(in.title(), 200));
        t.setCompanyName(blank(in.companyName()) ? null : clip(in.companyName(), 120));
        t.setInstructions(clip(in.instructions(), 1000));
        t.setDurationMinutes(in.durationMinutes());
        t.setPublished(in.published());
        t.setQuestions(qs);
        audit.logAs(by, id == null ? "MOCK_TEST_CREATED" : "MOCK_TEST_UPDATED", t.getTitle());
        return tests.save(t);
    }

    @Transactional
    public void deleteTest(Long id, String by) {
        MockTest t = tests.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        attempts.deleteAll(attempts.findByTestId(id));
        tests.delete(t);
        audit.logAs(by, "MOCK_TEST_DELETED", t.getTitle());
    }

    private static boolean blank(String s) { return s == null || s.isBlank(); }
    private static String clip(String s, int n) { return s == null || s.isBlank() ? null : s.trim().length() > n ? s.trim().substring(0, n) : s.trim(); }
    private static ResponseStatusException bad(String m) { return new ResponseStatusException(HttpStatus.BAD_REQUEST, m); }
}
