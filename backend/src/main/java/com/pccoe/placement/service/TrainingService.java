package com.pccoe.placement.service;

import com.pccoe.placement.i18n.LocalizedText;
import com.pccoe.placement.i18n.Msg;
import com.pccoe.placement.model.*;
import com.pccoe.placement.repo.StudentRepository;
import com.pccoe.placement.repo.TrainingAttendanceRepository;
import com.pccoe.placement.repo.TrainingSessionRepository;
import com.pccoe.placement.security.CollegeScope;
import com.pccoe.placement.security.CurrentUser;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Training sessions and attendance.
 *
 * During a session the trainer shows a QR code (and a 6-digit code for students whose camera won't scan) on the
 * projector. Both change every 30 seconds and the previous one is still accepted, so a code lives 30–60 seconds:
 * a photo forwarded to a friend outside the room is useless almost at once. Attendance can only be marked from
 * 15 minutes before the start until 30 minutes after the end, by a signed-in student the session is meant for.
 * Staff can also mark or remove students by hand.
 *
 * Compulsory sessions that have ended give each student an attendance percentage; the placement policy can require
 * a minimum before a student may register for drives (see PolicyService).
 */
@Service
public class TrainingService {
    static final int STEP_SECONDS = 30;
    static final Duration OPENS_BEFORE = Duration.ofMinutes(15), CLOSES_AFTER = Duration.ofMinutes(30);
    private static final SecureRandom RANDOM = new SecureRandom();

    public record Attendance(int attended, int held, Integer percent) {}
    public record SessionInput(String title, String category, String description, LocalDateTime startsAt, LocalDateTime endsAt,
                               String venue, String trainer, String college, List<String> departments, Integer passoutYear,
                               Boolean mandatory, Boolean notifyStudents) {}

    private final TrainingSessionRepository sessions;
    private final TrainingAttendanceRepository attendance;
    private final StudentRepository students;
    private final CurrentUser current;
    private final CollegeScope scope;
    private final NotificationService notifications;
    private final AuditService audit;
    Clock clock = Clock.system(ZoneId.of("Asia/Kolkata"));

    @Value("${app.public-url:http://localhost:5173}")
    String publicUrl;

    public TrainingService(TrainingSessionRepository sessions, TrainingAttendanceRepository attendance, StudentRepository students,
                           CurrentUser current, CollegeScope scope, NotificationService notifications, AuditService audit) {
        this.sessions = sessions;
        this.attendance = attendance;
        this.students = students;
        this.current = current;
        this.scope = scope;
        this.notifications = notifications;
        this.audit = audit;
    }

    private LocalDateTime now() { return LocalDateTime.now(clock); }

    // ------------------------------------------------------------------ rotating code

    static byte[] hmac(String secret, long sessionId, long window) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return mac.doFinal((sessionId + ":" + window).getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** Token carried in the QR link. */
    static String token(String secret, long sessionId, long window) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(Arrays.copyOf(hmac(secret, sessionId, window), 9));
    }

    /** 6-digit code to type in. */
    static String code(String secret, long sessionId, long window) {
        byte[] h = hmac(secret, sessionId, window);
        int v = ((h[20] & 0x7f) << 24) | ((h[21] & 0xff) << 16) | ((h[22] & 0xff) << 8) | (h[23] & 0xff);
        return String.format("%06d", v % 1_000_000);
    }

    long window() { return clock.instant().getEpochSecond() / STEP_SECONDS; }

    // ------------------------------------------------------------------ staff

    private boolean coordinator() { return current.user().getRole() == Enums.Role.COORDINATOR; }
    private String coordinatorDept() { return coordinator() ? current.user().getDepartment() : null; }

    /** Sessions a staff member may see: their college (if limited) and, for coordinators, their branch. */
    private boolean visible(TrainingSession t) {
        String c = scope.college();
        if (c != null && t.getCollege() != null && !t.getCollege().isBlank() && !c.equalsIgnoreCase(t.getCollege())) return false;
        String d = coordinatorDept();
        return d == null || t.getDepartments().isEmpty() || t.getDepartments().stream().anyMatch(d::equalsIgnoreCase);
    }

    private boolean staffMaySee(Student s) {
        if (!scope.allows(s)) return false;
        String d = coordinatorDept();
        return d == null || d.equalsIgnoreCase(s.getDepartment());
    }

    public TrainingSession get(Long id) {
        TrainingSession t = sessions.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (!visible(t)) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return t;
    }

    public List<Map<String, Object>> list() {
        Map<Long, Long> counts = new HashMap<>();
        for (Object[] r : attendance.countsBySession()) counts.put((Long) r[0], (Long) r[1]);
        List<Student> all = students.findAll();
        List<Map<String, Object>> out = new ArrayList<>();
        for (TrainingSession t : sessions.findAllByOrderByStartsAtDesc()) {
            if (!visible(t)) continue;
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("session", t);
            m.put("present", counts.getOrDefault(t.getId(), 0L));
            m.put("expected", all.stream().filter(t::appliesTo).filter(this::staffMaySee).count());
            m.put("state", state(t));
            out.add(m);
        }
        return out;
    }

    String state(TrainingSession t) {
        if (t.isCancelled()) return "CANCELLED";
        LocalDateTime n = now();
        if (n.isBefore(t.getStartsAt().minus(OPENS_BEFORE))) return "UPCOMING";
        if (n.isAfter(t.getEndsAt().plus(CLOSES_AFTER))) return "ENDED";
        return "OPEN";
    }

    @Transactional
    public TrainingSession create(SessionInput in) {
        TrainingSession t = new TrainingSession();
        apply(t, in);
        byte[] key = new byte[32];
        RANDOM.nextBytes(key);
        t.setSecret(Base64.getEncoder().encodeToString(key));
        t.setCreatedBy(current.username());
        sessions.save(t);
        cacheReset();
        audit.log("TRAINING_CREATED", t.getTitle() + " on " + t.getStartsAt());
        if (!Boolean.FALSE.equals(in.notifyStudents())) {
            List<Student> who = students.findAll().stream().filter(t::appliesTo).toList();
            notifications.notifyAll(who, Enums.NotificationType.ANNOUNCEMENT,
                    LocalizedText.of(Msg.of("training.new.title", "title", t.getTitle()),
                            Msg.of("seg.time", "start", t.getStartsAt().truncatedTo(java.time.temporal.ChronoUnit.MINUTES).toString(), "end", t.getEndsAt().toLocalTime().withSecond(0).withNano(0).toString()),
                            t.getVenue() == null ? null : Msg.of("seg.venue", "venue", t.getVenue()),
                            t.isMandatory() ? Msg.of("seg.trainingCounts") : null),
                    "/training");
        }
        return t;
    }

    @Transactional
    public TrainingSession update(Long id, SessionInput in) {
        TrainingSession t = get(id);
        apply(t, in);
        cacheReset();
        return sessions.save(t);
    }

    @Transactional
    public TrainingSession cancel(Long id) {
        TrainingSession t = get(id);
        t.setCancelled(true);
        sessions.save(t);
        cacheReset();
        audit.log("TRAINING_CANCELLED", t.getTitle());
        List<Student> who = students.findAll().stream().filter(t::appliesTo).toList();
        notifications.notifyAll(who, Enums.NotificationType.ANNOUNCEMENT,
                LocalizedText.of(Msg.of("training.cancelled.title", "title", t.getTitle()), Msg.of("training.cancelled.body", "start", t.getStartsAt().truncatedTo(java.time.temporal.ChronoUnit.MINUTES).toString())), "/training");
        return t;
    }

    private void apply(TrainingSession t, SessionInput in) {
        if (in.title() == null || in.title().isBlank()) throw bad("Give the session a title");
        if (in.startsAt() == null || in.endsAt() == null || !in.endsAt().isAfter(in.startsAt())) throw bad("The end time must be after the start time");
        if (Duration.between(in.startsAt(), in.endsAt()).toHours() > 12) throw bad("A session can be at most 12 hours long");
        t.setTitle(in.title().trim().length() > 150 ? in.title().trim().substring(0, 150) : in.title().trim());
        t.setCategory(in.category() != null && TrainingSession.CATEGORIES.contains(in.category()) ? in.category() : "OTHER");
        t.setDescription(in.description());
        t.setStartsAt(in.startsAt());
        t.setEndsAt(in.endsAt());
        t.setVenue(blankToNull(in.venue()));
        t.setTrainer(blankToNull(in.trainer()));
        String limit = scope.college();
        t.setCollege(limit != null ? limit : blankToNull(in.college()));
        String dept = coordinatorDept();
        t.setDepartments(dept != null ? List.of(dept) : in.departments() == null ? List.of() : in.departments().stream().filter(d -> d != null && !d.isBlank()).distinct().toList());
        t.setPassoutYear(in.passoutYear());
        t.setMandatory(!Boolean.FALSE.equals(in.mandatory()));
    }

    /** Who should be there and who is: for the attendance sheet. */
    public Map<String, Object> sheet(Long id) {
        TrainingSession t = get(id);
        Map<Long, TrainingAttendance> present = attendance.findBySessionId(id).stream().collect(Collectors.toMap(TrainingAttendance::getStudentId, a -> a));
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Student s : students.findAll()) {
            boolean applies = t.appliesTo(s);
            TrainingAttendance a = present.get(s.getId());
            if ((!applies && a == null) || !staffMaySee(s)) continue;
            Map<String, Object> r = new LinkedHashMap<>();
            r.put("studentId", s.getId());
            r.put("prn", s.getPrn());
            r.put("name", s.getName());
            r.put("department", s.getDepartment());
            r.put("present", a != null);
            if (a != null) { r.put("markedAt", a.getMarkedAt()); r.put("method", a.getMethod()); r.put("markedBy", a.getMarkedBy()); }
            rows.add(r);
        }
        rows.sort(Comparator.comparing((Map<String, Object> r) -> !(Boolean) r.get("present")).thenComparing(r -> (String) r.get("prn")));
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("session", t);
        m.put("state", state(t));
        m.put("students", rows);
        return m;
    }

    /** What the projector shows: the current QR link and code, and how many have marked so far. */
    public Map<String, Object> live(Long id) {
        TrainingSession t = get(id);
        long w = window();
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("state", state(t));
        m.put("present", attendance.countBySessionId(id));
        if ("OPEN".equals(state(t))) {
            String tok = token(t.getSecret(), id, w);
            m.put("url", publicUrl + "/attend/" + id + "?t=" + tok);
            m.put("code", code(t.getSecret(), id, w));
            m.put("secondsLeft", STEP_SECONDS - clock.instant().getEpochSecond() % STEP_SECONDS);
        }
        return m;
    }

    @Transactional
    public Map<String, Object> markByStaff(Long id, String prn) {
        TrainingSession t = get(id);
        Student s = students.findByPrnIgnoreCase(prn == null ? "" : prn.trim()).filter(this::staffMaySee)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No student with PRN " + prn));
        boolean added = attendance.findBySessionIdAndStudentId(id, s.getId()).isEmpty();
        if (added) attendance.save(new TrainingAttendance(id, s.getId(), "STAFF", current.username()));
        cacheReset();
        return Map.of("name", s.getName(), "added", added, "appliesToStudent", t.appliesTo(s));
    }

    @Transactional
    public void unmark(Long id, Long studentId) {
        get(id);
        Student s = students.findById(studentId).filter(this::staffMaySee).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        attendance.findBySessionIdAndStudentId(id, s.getId()).ifPresent(a -> {
            attendance.delete(a);
            audit.log("TRAINING_UNMARKED", s.getPrn() + " removed from " + id);
        });
        cacheReset();
    }

    /** Attendance of every student in scope, lowest first (for following up and for export). */
    public Map<String, Object> report(Integer passoutYear, String department) {
        List<TrainingSession> held = heldMandatory();
        Map<Long, Set<Long>> byStudent = new HashMap<>();
        for (TrainingAttendance a : attendance.findAll()) byStudent.computeIfAbsent(a.getStudentId(), k -> new HashSet<>()).add(a.getSessionId());
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Student s : students.findAll()) {
            if (!staffMaySee(s)) continue;
            if (passoutYear != null && !passoutYear.equals(s.getPassoutYear())) continue;
            if (department != null && !department.isBlank() && !department.equalsIgnoreCase(s.getDepartment())) continue;
            Attendance a = compute(s, held, byStudent.getOrDefault(s.getId(), Set.of()));
            if (a.held() == 0) continue;
            Map<String, Object> r = new LinkedHashMap<>();
            r.put("prn", s.getPrn());
            r.put("name", s.getName());
            r.put("department", s.getDepartment());
            r.put("passoutYear", s.getPassoutYear());
            r.put("attended", a.attended());
            r.put("held", a.held());
            r.put("percent", a.percent());
            rows.add(r);
        }
        rows.sort(Comparator.comparing((Map<String, Object> r) -> (Integer) r.get("percent")).thenComparing(r -> (String) r.get("prn")));
        return Map.of("students", rows);
    }

    // ------------------------------------------------------------------ students

    /** Marks the signed-in student present, from the QR link token or the typed 6-digit code. */
    @Transactional
    public Map<String, Object> attend(Student s, Long id, String token, String code) {
        TrainingSession t = sessions.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Session not found"));
        if (t.isCancelled()) throw bad("This session was cancelled");
        if (!t.appliesTo(s)) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "This session isn't for your branch or batch");
        String st = state(t);
        if (st.equals("UPCOMING")) throw bad("Attendance opens 15 minutes before the session starts");
        if (st.equals("ENDED")) throw bad("Attendance for this session has closed. Ask the trainer to mark you.");
        long w = window();
        boolean ok = false;
        for (long x : new long[]{w, w - 1}) {
            if (token != null && !token.isBlank() && java.security.MessageDigest.isEqual(token.trim().getBytes(), token(t.getSecret(), id, x).getBytes())) ok = true;
            if (code != null && !code.isBlank() && java.security.MessageDigest.isEqual(code.trim().getBytes(), code(t.getSecret(), id, x).getBytes())) ok = true;
        }
        if (!ok) throw bad("That code has expired. Scan the QR code on the screen again (it changes every 30 seconds).");
        var existing = attendance.findBySessionIdAndStudentId(id, s.getId());
        if (existing.isEmpty()) {
            attendance.save(new TrainingAttendance(id, s.getId(), token != null && !token.isBlank() ? "QR" : "CODE", null));
            cacheReset();
        }
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("title", t.getTitle());
        m.put("alreadyMarked", existing.isPresent());
        m.put("attendance", attendance(s));
        return m;
    }

    public Map<String, Object> mine(Student s) {
        Set<Long> attended = attendance.findByStudentId(s.getId()).stream().map(TrainingAttendance::getSessionId).collect(Collectors.toSet());
        List<Map<String, Object>> upcoming = new ArrayList<>(), past = new ArrayList<>();
        for (TrainingSession t : sessions.findAllByOrderByStartsAtDesc()) {
            if (!t.appliesTo(s) && !attended.contains(t.getId())) continue;
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("session", t);
            m.put("state", state(t));
            m.put("present", attended.contains(t.getId()));
            if (state(t).equals("ENDED") || t.isCancelled()) past.add(m); else upcoming.add(0, m);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("attendance", attendance(s));
        out.put("upcoming", upcoming);
        out.put("past", past);
        return out;
    }

    // ------------------------------------------------------------------ attendance %

    private volatile List<TrainingSession> heldCache;
    private volatile long heldCacheAt;

    void cacheReset() { heldCache = null; }

    /** Compulsory, not cancelled sessions that have finished (cached for a minute: eligibility checks call this a lot). */
    List<TrainingSession> heldMandatory() {
        List<TrainingSession> c = heldCache;
        if (c != null && System.currentTimeMillis() - heldCacheAt < 60_000) return c;
        LocalDateTime n = now();
        c = sessions.findAll().stream().filter(TrainingSession::isMandatory).filter(t -> !t.isCancelled()).filter(t -> t.getEndsAt().isBefore(n)).toList();
        heldCache = c;
        heldCacheAt = System.currentTimeMillis();
        return c;
    }

    public Attendance attendance(Student s) {
        Set<Long> mine = attendance.findByStudentId(s.getId()).stream().map(TrainingAttendance::getSessionId).collect(Collectors.toSet());
        return compute(s, heldMandatory(), mine);
    }

    static Attendance compute(Student s, List<TrainingSession> held, Set<Long> attendedIds) {
        int h = 0, a = 0;
        for (TrainingSession t : held) {
            if (!t.appliesTo(s)) continue;
            h++;
            if (attendedIds.contains(t.getId())) a++;
        }
        return new Attendance(a, h, h == 0 ? null : (int) Math.floor(100.0 * a / h));
    }

    // ------------------------------------------------------------------ helpers

    private static String when(TrainingSession t) {
        return DateTimeFormatter.ofPattern("EEE d MMM, h:mm a").format(t.getStartsAt()) + "–" + DateTimeFormatter.ofPattern("h:mm a").format(t.getEndsAt());
    }

    private static String blankToNull(String s) { return s == null || s.isBlank() ? null : s.trim(); }
    private static ResponseStatusException bad(String m) { return new ResponseStatusException(HttpStatus.BAD_REQUEST, m); }
}
