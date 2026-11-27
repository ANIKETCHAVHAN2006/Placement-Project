package com.pccoe.placement.service;

import com.pccoe.placement.model.*;
import com.pccoe.placement.repo.*;
import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.util.HtmlUtils;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.time.temporal.TemporalAdjusters;
import java.util.*;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * The weekly report for heads of department: one email per branch every Monday morning with last week's numbers,
 * the next two weeks' drives, students who are eligible but not registering, low training attendance, and the
 * skills companies said were missing. Sent only to college email addresses, because it names students.
 */
@Service
public class WeeklyReportService {
    private static final Logger log = LoggerFactory.getLogger(WeeklyReportService.class);
    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    private static final DateTimeFormatter D = DateTimeFormatter.ofPattern("d MMM");
    private static final DateTimeFormatter DT = DateTimeFormatter.ofPattern("EEE d MMM, h:mm a");

    private final HodContactRepository contacts;
    private final WeeklyReportLogRepository logs;
    private final StudentRepository students;
    private final PlacementRepository placements;
    private final ApplicationRepository applications;
    private final OpportunityRepository opportunities;
    private final DriveFeedbackRepository feedback;
    private final EligibilityService eligibility;
    private final PolicyService policy;
    private final TrainingService training;
    private final SettingsService settings;
    private final AuditService audit;
    private final ObjectProvider<JavaMailSender> mail;
    private final String from;
    private final String publicUrl;
    private final List<String> domains;
    private final boolean enabled;
    @Autowired(required = false) private MailBudget budget;
    @Autowired @org.springframework.context.annotation.Lazy private WeeklyReportService self;
    Clock clock = Clock.system(ZoneId.of("Asia/Kolkata"));

    public WeeklyReportService(HodContactRepository contacts, WeeklyReportLogRepository logs, StudentRepository students, PlacementRepository placements,
                               ApplicationRepository applications, OpportunityRepository opportunities, DriveFeedbackRepository feedback,
                               EligibilityService eligibility, PolicyService policy, TrainingService training, SettingsService settings, AuditService audit,
                               ObjectProvider<JavaMailSender> mail, @Value("${app.mail-from}") String from,
                               @Value("${app.public-url:http://localhost:5173}") String publicUrl,
                               @Value("${app.auth.allowed-email-domains:pccoepune.org}") String domains,
                               @Value("${app.reports.weekly-enabled:true}") boolean enabled) {
        this.contacts = contacts;
        this.logs = logs;
        this.students = students;
        this.placements = placements;
        this.applications = applications;
        this.opportunities = opportunities;
        this.feedback = feedback;
        this.eligibility = eligibility;
        this.policy = policy;
        this.training = training;
        this.settings = settings;
        this.audit = audit;
        this.mail = mail;
        this.from = from;
        this.publicUrl = publicUrl.replaceAll("/+$", "");
        this.domains = Arrays.stream(domains.split(",")).map(String::trim).map(s -> s.toLowerCase(Locale.ROOT)).filter(s -> !s.isEmpty()).toList();
        this.enabled = enabled;
    }

    private static ResponseStatusException bad(String m) { return new ResponseStatusException(HttpStatus.BAD_REQUEST, m); }
    private static String esc(Object o) { return o == null ? "" : HtmlUtils.htmlEscape(String.valueOf(o)); }
    private static boolean blank(String s) { return s == null || s.isBlank(); }
    private LocalDate today() { return LocalDate.now(clock); }

    /** The week the report covers: Monday to Sunday before the given day. */
    public static LocalDate weekStart(LocalDate day) { return day.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).minusWeeks(1); }
    /** Final-year batch: from July the next year's pass-outs. */
    static int batch(LocalDate day) { return day.getMonthValue() >= 7 ? day.getYear() + 1 : day.getYear(); }

    static boolean listed(String csv, String value) {
        if (blank(csv)) return true;
        for (String x : csv.split(",")) if (x.trim().equalsIgnoreCase(value)) return true;
        return false;
    }
    static boolean forBranch(Opportunity o, String dept, int batch) {
        return listed(o.getEligibleDepartments(), dept) && listed(o.getEligiblePassoutYears(), String.valueOf(batch));
    }

    // ------------------------------------------------------------------ contacts

    public record ContactInput(String department, String college, String name, String email, Boolean active) {}

    public List<HodContact> contacts() { return contacts.findAllByOrderByDepartmentAscNameAsc(); }

    @Transactional
    public HodContact saveContact(Long id, ContactInput in, User u) {
        HodContact c = id == null ? new HodContact() : contacts.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (blank(in.department())) throw bad("Choose the branch");
        String email = in.email() == null ? "" : in.email().trim().toLowerCase(Locale.ROOT);
        if (!EMAIL.matcher(email).matches()) throw bad("Enter a valid email address");
        String domain = email.substring(email.indexOf('@') + 1);
        if (!domains.isEmpty() && !domains.contains(domain))
            throw bad("The report names students, so it only goes to college addresses (@" + String.join(", @", domains) + ")");
        c.setDepartment(in.department().trim());
        // a college-limited officer manages only their own college's report
        c.setCollege(!blank(u.getCollege()) ? u.getCollege() : blank(in.college()) ? null : in.college().trim());
        c.setName(blank(in.name()) ? null : in.name().trim());
        c.setEmail(email);
        c.setActive(in.active() == null || in.active());
        contacts.save(c);
        audit.logAs(u.getUsername(), id == null ? "HOD_CONTACT_ADDED" : "HOD_CONTACT_UPDATED", c.getDepartment() + ": " + email);
        return c;
    }

    @Transactional
    public void deleteContact(Long id, User u) {
        HodContact c = contacts.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        contacts.delete(c);
        audit.logAs(u.getUsername(), "HOD_CONTACT_REMOVED", c.getDepartment() + ": " + c.getEmail());
    }

    public List<WeeklyReportLog> recent() { return logs.findTop50ByOrderBySentAtDesc(); }

    // ------------------------------------------------------------------ the report

    /** All the numbers for one branch (optionally one college) for the week starting {@code from}. */
    @Transactional(readOnly = true)
    public Map<String, Object> data(String dept, String college, LocalDate from) {
        LocalDateTime start = from.atStartOfDay(), end = from.plusDays(7).atStartOfDay(), now = LocalDateTime.now(clock);
        int batch = batch(from.plusDays(6));
        Predicate<Student> inScope = s -> dept.equalsIgnoreCase(s.getDepartment()) && (blank(college) || college.equalsIgnoreCase(s.getCollege()));
        List<Student> branch = students.findByDepartmentIgnoreCase(dept).stream().filter(inScope).toList();
        List<Student> cohort = branch.stream().filter(s -> Objects.equals(s.getPassoutYear(), batch)).toList();
        Set<Long> ids = cohort.stream().map(Student::getId).collect(Collectors.toSet());
        Set<Long> branchIds = branch.stream().map(Student::getId).collect(Collectors.toSet());

        Map<String, Object> m = new LinkedHashMap<>();
        m.put("department", dept);
        m.put("college", college);
        m.put("batch", batch);
        m.put("weekStart", from);
        m.put("weekEnd", from.plusDays(6));

        // where the batch stands
        long placed = cohort.stream().filter(s -> s.getPlacementStatus() == Enums.PlacementStatus.PLACED).count();
        long out = cohort.stream().filter(s -> s.getPlacementStatus() == Enums.PlacementStatus.HIGHER_STUDIES || s.getPlacementStatus() == Enums.PlacementStatus.OPTED_OUT).count();
        long seeking = cohort.size() - out;
        List<Placement> ps = placements.findAllByOrderByCreatedAtDesc().stream()
                .filter(p -> p.getStudentId() != null && ids.contains(p.getStudentId()) && p.getJobType() != Enums.JobType.INTERNSHIP).toList();
        List<Double> pk = ps.stream().map(Placement::getPackageLpa).filter(Objects::nonNull).sorted().toList();
        Map<String, Object> standing = new LinkedHashMap<>();
        standing.put("students", cohort.size());
        standing.put("placed", placed);
        standing.put("notSeeking", out);
        standing.put("percent", seeking == 0 ? null : Math.round(1000.0 * placed / seeking) / 10.0);
        standing.put("highest", pk.isEmpty() ? null : pk.get(pk.size() - 1));
        standing.put("median", pk.isEmpty() ? null : pk.size() % 2 == 1 ? pk.get(pk.size() / 2) : (pk.get(pk.size() / 2 - 1) + pk.get(pk.size() / 2)) / 2);
        m.put("standing", standing);

        // last week
        List<Opportunity> all = opportunities.findAllByOrderByCreatedAtDesc();
        List<Map<String, Object>> newDrives = all.stream()
                .filter(o -> o.getPublishedAt() != null && !o.getPublishedAt().isBefore(start) && o.getPublishedAt().isBefore(end) && forBranch(o, dept, batch))
                .map(o -> Map.<String, Object>of("company", o.getCompany().getName(), "role", o.getRole())).toList();
        long registrations = 0;
        for (Student s : cohort) registrations += applications.findByStudentIdOrderByAppliedAtDesc(s.getId()).stream()
                .filter(a -> a.getAppliedAt() != null && !a.getAppliedAt().isBefore(start) && a.getAppliedAt().isBefore(end)).count();
        List<Map<String, Object>> newPlacements = placements.findAllByOrderByCreatedAtDesc().stream()
                .filter(p -> p.getStudentId() != null && branchIds.contains(p.getStudentId()) && !p.getCreatedAt().isBefore(start) && p.getCreatedAt().isBefore(end))
                .map(p -> { Map<String, Object> x = new LinkedHashMap<>(); x.put("name", p.getStudentName()); x.put("prn", p.getPrn());
                    x.put("company", p.getCompanyName()); x.put("package", p.getPackageLpa()); x.put("internship", p.getJobType() == Enums.JobType.INTERNSHIP); return x; }).toList();
        m.put("week", Map.of("newDrives", newDrives, "registrations", registrations, "placements", newPlacements));

        // the next two weeks: open drives for this branch, how many could register and how many did
        List<Opportunity> open = all.stream().filter(o -> o.getStatus() == Enums.OpportunityStatus.PUBLISHED && forBranch(o, dept, batch)).toList();
        Map<Long, Set<Long>> registeredBy = new HashMap<>();
        for (Opportunity o : open) registeredBy.put(o.getId(), applications.findByOpportunityIdOrderByAppliedAtAsc(o.getId()).stream()
                .map(a -> a.getStudent().getId()).filter(ids::contains).collect(Collectors.toSet()));
        List<Student> seekers = cohort.stream().filter(s -> s.getPlacementStatus() == null || s.getPlacementStatus() == Enums.PlacementStatus.NOT_PLACED
                || s.getPlacementStatus() == Enums.PlacementStatus.INTERNSHIP || s.getPlacementStatus() == Enums.PlacementStatus.PLACED).toList();
        Map<Long, List<Long>> eligibleFor = new HashMap<>();   // student -> open drives they may register for
        for (Opportunity o : open) for (Student s : seekers) if (eligibility.isEligible(s, o)) eligibleFor.computeIfAbsent(s.getId(), k -> new ArrayList<>()).add(o.getId());
        List<Map<String, Object>> upcoming = new ArrayList<>();
        for (Opportunity o : open) {
            LocalDateTime next = o.getRegistrationDeadline();
            if (next == null || next.isBefore(now) || next.isAfter(now.plusDays(14))) continue;
            long elig = eligibleFor.values().stream().filter(l -> l.contains(o.getId())).count();
            Map<String, Object> x = new LinkedHashMap<>();
            x.put("company", o.getCompany().getName());
            x.put("role", o.getRole());
            x.put("deadline", next);
            x.put("eligible", elig);
            x.put("registered", registeredBy.get(o.getId()).size());
            upcoming.add(x);
        }
        upcoming.sort(Comparator.comparing(x -> (LocalDateTime) x.get("deadline")));
        m.put("upcoming", upcoming);

        // eligible for open drives but registered for none of them (and not placed yet)
        List<Map<String, Object>> quiet = new ArrayList<>();
        for (Student s : seekers) {
            if (s.getPlacementStatus() == Enums.PlacementStatus.PLACED) continue;
            List<Long> el = eligibleFor.getOrDefault(s.getId(), List.of());
            if (el.size() < 2) continue;
            if (el.stream().anyMatch(id -> registeredBy.get(id).contains(s.getId()))) continue;
            Map<String, Object> x = new LinkedHashMap<>();
            x.put("name", s.getName());
            x.put("prn", s.getPrn());
            x.put("cgpa", s.getCgpa());
            x.put("eligibleDrives", el.size());
            quiet.add(x);
        }
        quiet.sort(Comparator.comparing((Map<String, Object> x) -> -((Integer) x.get("eligibleDrives"))).thenComparing(x -> -(x.get("cgpa") == null ? 0 : (Double) x.get("cgpa"))));
        m.put("notRegistering", quiet);

        // training attendance below the policy minimum (or 75% when no minimum is set)
        int min = policy.get().trainingMinPercent() > 0 ? policy.get().trainingMinPercent() : 75;
        List<Map<String, Object>> low = new ArrayList<>();
        for (Student s : cohort) {
            TrainingService.Attendance a = training.attendance(s);
            if (a.percent() == null || a.held() == 0 || a.percent() >= min) continue;
            low.add(Map.of("name", s.getName(), "prn", s.getPrn(), "percent", a.percent(), "attended", a.attended(), "held", a.held()));
        }
        low.sort(Comparator.comparing(x -> (Integer) x.get("percent")));
        m.put("trainingMin", min);
        m.put("lowAttendance", low);

        // what companies said students lacked (last 60 days, drives open to this branch)
        Map<Long, Opportunity> byId = all.stream().collect(Collectors.toMap(Opportunity::getId, o -> o));
        List<Map<String, Object>> gaps = new ArrayList<>();
        for (DriveFeedback f : feedback.findBySubmittedAtIsNotNullOrderBySubmittedAtDesc()) {
            if (f.getSubmittedAt().isBefore(end.minusDays(60)) || blank(f.getSkillsGap())) continue;
            Opportunity o = byId.get(f.getOpportunityId());
            if (o == null || !listed(o.getEligibleDepartments(), dept)) continue;
            gaps.add(Map.of("company", o.getCompany().getName(), "skillsGap", f.getSkillsGap()));
        }
        m.put("skillsGaps", gaps);
        return m;
    }

    @SuppressWarnings("unchecked")
    public String html(Map<String, Object> d) {
        StringBuilder b = new StringBuilder();
        String collegeName = settings.get(SettingsService.COLLEGE_NAME, "PCCOE");
        LocalDate ws = (LocalDate) d.get("weekStart"), we = (LocalDate) d.get("weekEnd");
        b.append("<!DOCTYPE html><html><head><meta charset=\"utf-8\"><title>Weekly placement report</title></head>")
                .append("<body style=\"margin:0;background:#f5f6fa;font-family:Segoe UI,Arial,sans-serif;color:#1c2033\">")
                .append("<div style=\"max-width:680px;margin:0 auto;padding:20px\">")
                .append("<div style=\"background:#fff;border-radius:12px;padding:20px 24px;border:1px solid #e5e7ef\">")
                .append("<div style=\"font-size:12px;color:#6b7086;text-transform:uppercase;letter-spacing:.05em\">").append(esc(collegeName)).append(" · Training &amp; Placement Cell</div>")
                .append("<h1 style=\"font-size:22px;margin:6px 0 2px\">Weekly placement report: ").append(esc(d.get("department"))).append("</h1>")
                .append("<div style=\"color:#6b7086;font-size:14px\">Week of ").append(ws.format(D)).append(" to ").append(we.format(D)).append(" ").append(we.getYear())
                .append(" · ").append(d.get("batch")).append(" batch").append(d.get("college") == null ? "" : " · " + esc(d.get("college"))).append("</div>");

        Map<String, Object> st = (Map<String, Object>) d.get("standing");
        b.append("<table role=\"presentation\" style=\"width:100%;margin:18px 0;border-collapse:separate;border-spacing:8px 0\"><tr>");
        tile(b, "Placed", st.get("placed") + " of " + ((Number) st.get("students")).longValue(), st.get("percent") == null ? "" : st.get("percent") + "% of those seeking jobs");
        tile(b, "Highest package", st.get("highest") == null ? "—" : lpa((Double) st.get("highest")), "");
        tile(b, "Median package", st.get("median") == null ? "—" : lpa((Double) st.get("median")), "");
        b.append("</tr></table>");

        Map<String, Object> wk = (Map<String, Object>) d.get("week");
        List<Map<String, Object>> np = (List<Map<String, Object>>) wk.get("placements");
        List<Map<String, Object>> nd = (List<Map<String, Object>>) wk.get("newDrives");
        h2(b, "Last week");
        b.append("<p style=\"margin:4px 0\">").append(nd.size()).append(nd.size() == 1 ? " new drive" : " new drives").append(" open to the branch")
                .append(nd.isEmpty() ? "" : ": " + nd.stream().map(x -> esc(x.get("company")) + " (" + esc(x.get("role")) + ")").collect(Collectors.joining(", ")))
                .append(". ").append(wk.get("registrations")).append(" registrations by students. ")
                .append(np.isEmpty() ? "No new offers accepted." : np.size() + (np.size() == 1 ? " offer accepted:" : " offers accepted:")).append("</p>");
        if (!np.isEmpty()) {
            b.append("<ul style=\"margin:4px 0 0;padding-left:20px\">");
            for (Map<String, Object> x : np) b.append("<li>").append(esc(x.get("name"))).append(" (").append(esc(x.get("prn"))).append("), ").append(esc(x.get("company")))
                    .append(x.get("package") == null ? "" : ", " + lpa((Double) x.get("package"))).append(Boolean.TRUE.equals(x.get("internship")) ? " (internship)" : "").append("</li>");
            b.append("</ul>");
        }

        List<Map<String, Object>> up = (List<Map<String, Object>>) d.get("upcoming");
        h2(b, "Registration closing in the next two weeks");
        if (up.isEmpty()) b.append("<p style=\"margin:4px 0;color:#6b7086\">No drives for this branch close in the next two weeks.</p>");
        else {
            b.append("<table style=\"width:100%;border-collapse:collapse;font-size:14px\"><tr style=\"text-align:left;color:#6b7086\"><th style=\"padding:4px 0\">Drive</th><th>Closes</th><th style=\"text-align:right\">Registered / eligible</th></tr>");
            for (Map<String, Object> x : up) {
                long r = ((Number) x.get("registered")).longValue(), e = ((Number) x.get("eligible")).longValue();
                boolean lowTurnout = e > 0 && r * 2 < e;
                b.append("<tr style=\"border-top:1px solid #e5e7ef\"><td style=\"padding:6px 0\"><b>").append(esc(x.get("company"))).append("</b><br><span style=\"color:#6b7086\">").append(esc(x.get("role")))
                        .append("</span></td><td>").append(((LocalDateTime) x.get("deadline")).format(DT)).append("</td><td style=\"text-align:right;")
                        .append(lowTurnout ? "color:#b42318;font-weight:600" : "").append("\">").append(r).append(" / ").append(e).append("</td></tr>");
            }
            b.append("</table><p style=\"font-size:12px;color:#6b7086;margin:4px 0\">Red: fewer than half the eligible students have registered.</p>");
        }

        List<Map<String, Object>> q = (List<Map<String, Object>>) d.get("notRegistering");
        h2(b, "Eligible but not registering (" + q.size() + ")");
        if (q.isEmpty()) b.append("<p style=\"margin:4px 0;color:#6b7086\">Every unplaced student is registering for at least one drive they can apply to.</p>");
        else {
            b.append("<p style=\"margin:4px 0\">Not placed, eligible for two or more open drives, registered for none. A word from the department often helps.</p><ul style=\"margin:4px 0;padding-left:20px\">");
            q.stream().limit(25).forEach(x -> b.append("<li>").append(esc(x.get("name"))).append(" (").append(esc(x.get("prn"))).append(")")
                    .append(x.get("cgpa") == null ? "" : ", CGPA " + x.get("cgpa")).append(", eligible for ").append(x.get("eligibleDrives")).append(" drives</li>"));
            if (q.size() > 25) b.append("<li>and ").append(q.size() - 25).append(" more (see the portal)</li>");
            b.append("</ul>");
        }

        List<Map<String, Object>> low = (List<Map<String, Object>>) d.get("lowAttendance");
        h2(b, "Training attendance below " + d.get("trainingMin") + "% (" + low.size() + ")");
        if (low.isEmpty()) b.append("<p style=\"margin:4px 0;color:#6b7086\">Nobody in the batch is below " + d.get("trainingMin") + "%.</p>");
        else {
            b.append("<ul style=\"margin:4px 0;padding-left:20px\">");
            low.stream().limit(20).forEach(x -> b.append("<li>").append(esc(x.get("name"))).append(" (").append(esc(x.get("prn"))).append("), ")
                    .append(x.get("percent")).append("% (").append(x.get("attended")).append(" of ").append(x.get("held")).append(")</li>"));
            if (low.size() > 20) b.append("<li>and ").append(low.size() - 20).append(" more</li>");
            b.append("</ul>");
        }

        List<Map<String, Object>> gaps = (List<Map<String, Object>>) d.get("skillsGaps");
        if (!gaps.isEmpty()) {
            h2(b, "What recruiters said students lacked");
            for (Map<String, Object> g : gaps) b.append("<p style=\"margin:6px 0\"><b>").append(esc(g.get("company"))).append(":</b> ").append(esc(g.get("skillsGap"))).append("</p>");
        }

        b.append("<p style=\"margin:20px 0 0;font-size:13px\"><a href=\"").append(esc(publicUrl)).append("/login\" style=\"color:#4338ca\">Open the placement portal</a> for details.</p>")
                .append("</div><p style=\"font-size:11px;color:#8a8fa3;text-align:center;margin:12px 0\">Sent every Monday to heads of department by the Training &amp; Placement Cell. ")
                .append("It names students: please don't forward it outside the college.</p></div></body></html>");
        return b.toString();
    }

    private static String lpa(Double v) { return v == null ? "—" : (v % 1 == 0 ? String.valueOf(v.intValue()) : String.valueOf(Math.round(v * 100) / 100.0)) + " LPA"; }
    private static void h2(StringBuilder b, String t) { b.append("<h2 style=\"font-size:16px;margin:20px 0 6px;border-bottom:1px solid #e5e7ef;padding-bottom:4px\">").append(esc(t)).append("</h2>"); }
    private static void tile(StringBuilder b, String label, String value, String hint) {
        b.append("<td style=\"background:#f5f6fa;border-radius:10px;padding:10px 12px;vertical-align:top\"><div style=\"font-size:12px;color:#6b7086\">").append(esc(label))
                .append("</div><div style=\"font-size:20px;font-weight:700\">").append(esc(value)).append("</div>")
                .append(hint.isEmpty() ? "" : "<div style=\"font-size:11px;color:#6b7086\">" + esc(hint) + "</div>").append("</td>");
    }

    @Transactional(readOnly = true)
    public String preview(String dept, String college) { return html(data(dept, college, weekStart(today()))); }

    // ------------------------------------------------------------------ sending

    private boolean sendHtml(String to, String subject, String html) throws Exception {
        JavaMailSender sender = mail.getIfAvailable();
        if (sender == null) throw new IllegalStateException("No mail server is set up");
        if (budget != null && !budget.tryReserve(MailBudget.Kind.NORMAL)) throw new IllegalStateException("Today's email allowance is used up");
        try {
            MimeMessage m = sender.createMimeMessage();
            MimeMessageHelper h = new MimeMessageHelper(m, true, "UTF-8");
            h.setFrom(from);
            h.setTo(to);
            h.setSubject(subject);
            h.setText(HtmlUtils.htmlUnescape(html.replaceAll("<(br|/p|/li|/tr|/h[12])>", "\n").replaceAll("<[^>]+>", "")).replaceAll("\n{3,}", "\n\n").trim(), html);
            sender.send(m);
            if (budget != null) budget.recordResult(true, null);
            return true;
        } catch (Exception e) {
            if (budget != null) budget.recordResult(false, e.getMessage());
            throw e;
        }
    }

    private WeeklyReportLog sendTo(HodContact c, LocalDate week, boolean manual) {
        WeeklyReportLog l = new WeeklyReportLog();
        l.setWeekStart(week);
        l.setContactId(c.getId());
        l.setEmail(c.getEmail());
        l.setDepartment(c.getDepartment());
        l.setManual(manual);
        try {
            Map<String, Object> d = data(c.getDepartment(), c.getCollege(), week);
            l.setOk(sendHtml(c.getEmail(), "Weekly placement report: " + c.getDepartment() + ", week of " + week.format(D), html(d)));
        } catch (Exception e) {
            l.setOk(false);
            String msg = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            l.setError(msg.length() > 300 ? msg.substring(0, 300) : msg);
            log.warn("Weekly report to {} not sent: {}", c.getEmail(), msg);
        }
        return logs.save(l);
    }

    /** "Send now" for one contact: last week's report, right away. */
    @Transactional
    public WeeklyReportLog sendNow(Long contactId, User u) {
        HodContact c = contacts.findById(contactId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        WeeklyReportLog l = sendTo(c, weekStart(today()), true);
        audit.logAs(u.getUsername(), "WEEKLY_REPORT_SENT", c.getDepartment() + " -> " + c.getEmail() + (l.isOk() ? "" : " (failed)"));
        return l;
    }

    /** Monday 8:00: every active contact, once per week (a restart doesn't send twice). */
    @Scheduled(cron = "${app.reports.weekly-cron:0 0 8 * * MON}", zone = "Asia/Kolkata")
    public void weekly() { if (enabled) self.runWeekly(today()); }

    @Transactional
    public int runWeekly(LocalDate day) {
        LocalDate week = weekStart(day);
        int sent = 0;
        for (HodContact c : contacts.findByActiveTrue()) {
            if (logs.existsByWeekStartAndContactIdAndOkTrueAndManualFalse(week, c.getId())) continue;
            if (sendTo(c, week, false).isOk()) sent++;
        }
        if (sent > 0) log.info("Weekly reports sent: {}", sent);
        return sent;
    }
}
