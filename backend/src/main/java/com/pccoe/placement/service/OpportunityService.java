package com.pccoe.placement.service;

import com.pccoe.placement.i18n.LocalizedText;
import com.pccoe.placement.i18n.Msg;
import com.pccoe.placement.model.*;
import com.pccoe.placement.repo.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.*;

@Service
public class OpportunityService {
    private final OpportunityRepository opportunities;
    private final CompanyRepository companies;
    private final StudentRepository students;
    private final ApplicationRepository applications;
    private final ImportedNoticeRepository imports;
    private final EligibilityService eligibility;
    private final NotificationService notifications;
    private final AuditService audit;

    public OpportunityService(OpportunityRepository opportunities, CompanyRepository companies,
                              StudentRepository students, ApplicationRepository applications,
                              ImportedNoticeRepository imports, EligibilityService eligibility,
                              NotificationService notifications, AuditService audit) {
        this.opportunities = opportunities;
        this.companies = companies;
        this.students = students;
        this.applications = applications;
        this.imports = imports;
        this.eligibility = eligibility;
        this.notifications = notifications;
        this.audit = audit;
    }

    public Opportunity get(Long id) {
        return opportunities.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Opportunity not found"));
    }

    /** Student-visible status label: OPEN, CLOSING_SOON, CLOSED, UPCOMING. */
    public static String displayStatus(Opportunity o) {
        LocalDateTime now = LocalDateTime.now();
        if (o.getStatus() == Enums.OpportunityStatus.CLOSED || o.getStatus() == Enums.OpportunityStatus.ARCHIVED) return "CLOSED";
        if (o.getRegistrationStart() != null && o.getRegistrationStart().isAfter(now)) return "UPCOMING";
        if (o.getRegistrationDeadline() != null) {
            if (o.getRegistrationDeadline().isBefore(now)) return "CLOSED";
            if (o.getRegistrationDeadline().isBefore(now.plusHours(48))) return "CLOSING_SOON";
        }
        return "OPEN";
    }

    public boolean registrationOpen(Opportunity o) {
        String s = displayStatus(o);
        return o.getStatus() == Enums.OpportunityStatus.PUBLISHED && (s.equals("OPEN") || s.equals("CLOSING_SOON"));
    }

    /** Opportunity + the student's eligibility + application, as shown on cards and the detail page. */
    public Map<String, Object> viewFor(Student s, Opportunity o, Application app) {
        EligibilityService.Result r = eligibility.evaluate(s, o);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("opportunity", o);
        m.put("displayStatus", displayStatus(o));
        m.put("eligible", r.eligible());
        m.put("eligibility", r);
        m.put("registrationOpen", registrationOpen(o));
        if (app != null) {
            Map<String, Object> a = new LinkedHashMap<>();
            a.put("id", app.getId());
            a.put("status", app.getStatus());
            a.put("appliedAt", app.getAppliedAt());
            a.put("answers", app.getAnswers());
            m.put("application", a);
        }
        return m;
    }

    public List<Map<String, Object>> listForStudent(Student s, boolean internshipsOnly) {
        Map<Long, Application> myApps = new HashMap<>();
        for (Application a : applications.findByStudentIdOrderByAppliedAtDesc(s.getId()))
            myApps.put(a.getOpportunity().getId(), a);
        List<Opportunity> visible = opportunities.findByStatusInOrderByCreatedAtDesc(
                List.of(Enums.OpportunityStatus.PUBLISHED, Enums.OpportunityStatus.CLOSED));
        List<Map<String, Object>> out = new ArrayList<>();
        for (Opportunity o : visible) {
            if (internshipsOnly && !o.isInternship()) continue;
            out.add(viewFor(s, o, myApps.get(o.getId())));
        }
        // open first, then by deadline
        out.sort(Comparator.comparing((Map<String, Object> m) -> "CLOSED".equals(m.get("displayStatus")))
                .thenComparing(m -> Optional.ofNullable(((Opportunity) m.get("opportunity")).getRegistrationDeadline())
                        .orElse(LocalDateTime.MAX)));
        return out;
    }

    public Map<String, Object> detailForStudent(Student s, Long id) {
        Opportunity o = get(id);
        if (o.getStatus() != Enums.OpportunityStatus.PUBLISHED && o.getStatus() != Enums.OpportunityStatus.CLOSED)
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Opportunity not found");
        Application app = applications.findByStudentIdAndOpportunityId(s.getId(), id).orElse(null);
        return viewFor(s, o, app);
    }

    // ------------------------------------------------------------------ admin

    /** Validates the registration form built by the admin and gives every question a stable id. */
    static List<RegistrationQuestion> cleanQuestions(List<RegistrationQuestion> in) {
        List<RegistrationQuestion> out = new ArrayList<>();
        if (in == null) return out;
        if (in.size() > 20) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A registration form can have at most 20 questions");
        Set<String> ids = new HashSet<>();
        for (RegistrationQuestion q : in) {
            if (q == null) continue;
            String label = q.label() == null ? "" : q.label().trim();
            if (label.isEmpty()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Every question needs a label");
            if (label.length() > 300) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Question is too long: " + label.substring(0, 40) + "…");
            String type = q.type() == null ? "TEXT" : q.type().trim().toUpperCase(Locale.ROOT);
            if (type == null || !RegistrationQuestion.TYPES.contains(type)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown question type: " + type);
            List<String> options = new ArrayList<>();
            if ("CHOICE".equals(type)) {
                if (q.options() != null) for (String opt : q.options()) {
                    if (opt != null && !opt.isBlank() && !options.contains(opt.trim()) && opt.trim().length() <= 200) options.add(opt.trim());
                }
                if (options.size() < 2) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "\"" + label + "\" needs at least two options");
            }
            String id = q.id() == null || !q.id().matches("[A-Za-z0-9_-]{1,40}") ? null : q.id();
            while (id == null || ids.contains(id)) id = "q" + UUID.randomUUID().toString().substring(0, 8);
            ids.add(id);
            String help = q.help() == null || q.help().isBlank() ? null : q.help().trim();
            if (help != null && help.length() > 300) help = help.substring(0, 300);
            out.add(new RegistrationQuestion(id, label, type, options.isEmpty() ? null : options, q.required(), help));
        }
        return out;
    }

    @Transactional
    public Opportunity save(Long id, Opportunity in) {
        if (in.getRole() == null || in.getRole().isBlank())
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Role is required");
        if (in.getCompany() == null || in.getCompany().getId() == null)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Company is required");
        Company c = companies.findById(in.getCompany().getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Company not found"));
        in.setRegistrationQuestions(cleanQuestions(in.getRegistrationQuestions()));
        Opportunity o;
        if (id == null) {
            o = in;
            o.setId(null);
            o.setCreatedAt(LocalDateTime.now());
            if (o.getStatus() == null) o.setStatus(Enums.OpportunityStatus.DRAFT);
            if (o.getNoticeDate() == null) o.setNoticeDate(LocalDateTime.now());
            // Publishing always goes through publish() so students get notified.
            Enums.OpportunityStatus wanted = o.getStatus();
            if (wanted == Enums.OpportunityStatus.PUBLISHED) o.setStatus(Enums.OpportunityStatus.DRAFT);
            o.setCompany(c);
            o.setUpdatedAt(LocalDateTime.now());
            o = opportunities.save(o);
            audit.log("OPPORTUNITY_CREATE", c.getName() + " - " + o.getRole() + " (#" + o.getId() + ")");
            if (wanted == Enums.OpportunityStatus.PUBLISHED) o = publish(o.getId());
            return o;
        }
        o = get(id);
        Enums.OpportunityStatus keep = o.getStatus();
        LocalDateTime created = o.getCreatedAt();
        LocalDateTime published = o.getPublishedAt();
        Long importId = o.getImportedNoticeId();
        Enums.OpportunitySource source = o.getSource();
        in.setId(id);
        in.setCompany(c);
        in.setStatus(keep);
        in.setCreatedAt(created);
        in.setPublishedAt(published);
        in.setImportedNoticeId(importId);
        in.setSource(source);
        in.setUpdatedAt(LocalDateTime.now());
        Opportunity saved = opportunities.save(in);
        audit.log("OPPORTUNITY_UPDATE", c.getName() + " - " + saved.getRole() + " (#" + id + ")");
        return saved;
    }

    @Transactional
    public Opportunity publish(Long id) {
        Opportunity o = get(id);
        if (o.getStatus() == Enums.OpportunityStatus.PUBLISHED) return o;
        o.setStatus(Enums.OpportunityStatus.PUBLISHED);
        o.setPublishedAt(LocalDateTime.now());
        o.setPublishAt(null);
        o.setUpdatedAt(LocalDateTime.now());
        opportunities.save(o);
        if (o.getImportedNoticeId() != null) {
            imports.findById(o.getImportedNoticeId()).ifPresent(n -> {
                n.setStatus(Enums.ImportStatus.PUBLISHED);
                imports.save(n);
            });
        }
        List<Student> eligibleStudents = eligibleStudents(o);
        boolean intern = o.isInternship();
        LocalizedText text = LocalizedText.of(Msg.of(intern ? "internship.new.title" : "drive.new.title", "company", o.getCompany().getName()),
                Msg.of("seg.role", "role", o.getRole()),
                o.getPackageLpa() != null ? Msg.of("seg.package", "lpa", o.getPackageLpa())
                        : o.getStipendPerMonth() != null ? Msg.of("seg.stipend", "amount", String.format("%,d", o.getStipendPerMonth())) : null,
                o.getLocation() != null ? Msg.of("seg.location", "location", o.getLocation()) : null,
                o.getRegistrationDeadline() != null ? Msg.of("seg.registerBy", "deadline", o.getRegistrationDeadline().truncatedTo(java.time.temporal.ChronoUnit.MINUTES).toString()) : null);
        notifications.notifyAll(eligibleStudents,
                intern ? Enums.NotificationType.NEW_INTERNSHIP : Enums.NotificationType.NEW_OPPORTUNITY,
                text, "/opportunities/" + o.getId());
        audit.log("OPPORTUNITY_PUBLISH", o.getCompany().getName() + " - " + o.getRole() + " (#" + id + "), notified "
                + eligibleStudents.size() + " eligible students");
        return o;
    }

    @Transactional
    public Opportunity schedule(Long id, LocalDateTime when) {
        Opportunity o = get(id);
        if (when == null || when.isBefore(LocalDateTime.now()))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Publish time must be in the future");
        o.setStatus(Enums.OpportunityStatus.SCHEDULED);
        o.setPublishAt(when);
        audit.log("OPPORTUNITY_SCHEDULE", "#" + id + " at " + when);
        return opportunities.save(o);
    }

    @Transactional
    public Opportunity setStatus(Long id, Enums.OpportunityStatus status) {
        if (status == Enums.OpportunityStatus.PUBLISHED) return publish(id);
        Opportunity o = get(id);
        o.setStatus(status);
        o.setUpdatedAt(LocalDateTime.now());
        audit.log("OPPORTUNITY_STATUS", "#" + id + " -> " + status);
        return opportunities.save(o);
    }

    @Transactional
    public void delete(Long id) {
        Opportunity o = get(id);
        if (applications.countByOpportunityId(id) > 0)
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Opportunity has applications; archive it instead");
        opportunities.delete(o);
        audit.log("OPPORTUNITY_DELETE", "#" + id);
    }

    public List<Student> eligibleStudents(Opportunity o) {
        return students.findAll().stream()
                .filter(s -> s.getPlacementStatus() != Enums.PlacementStatus.OPTED_OUT)
                .filter(s -> eligibility.isEligible(s, o))
                .toList();
    }

    public List<Map<String, Object>> adminList() {
        List<Map<String, Object>> out = new ArrayList<>();
        for (Opportunity o : opportunities.findAllByOrderByCreatedAtDesc()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("opportunity", o);
            m.put("displayStatus", displayStatus(o));
            m.put("applications", applications.countByOpportunityId(o.getId()));
            out.add(m);
        }
        return out;
    }

    // ------------------------------------------------------------------ calendar

    public record CalendarEvent(String date, String type, String title, Long opportunityId, String company, String role) {}

    public static List<CalendarEvent> events(Opportunity o) {
        List<CalendarEvent> ev = new ArrayList<>();
        String c = o.getCompany().getName();
        add(ev, o.getRegistrationDeadline(), "DEADLINE", "Registration deadline", o, c);
        add(ev, o.getPresentationDate(), "PRESENTATION", "Pre-placement talk", o, c);
        add(ev, o.getDriveDate(), "DRIVE", "Recruitment drive", o, c);
        add(ev, o.getAptitudeTestDate(), "APTITUDE_TEST", "Aptitude test", o, c);
        add(ev, o.getTechnicalTestDate(), "TECHNICAL_TEST", "Technical test", o, c);
        add(ev, o.getGroupDiscussionDate(), "GD", "Group discussion", o, c);
        add(ev, o.getTechnicalInterviewDate(), "INTERVIEW", "Technical interview", o, c);
        add(ev, o.getHrInterviewDate(), "INTERVIEW", "HR interview", o, c);
        add(ev, o.getResultDate(), "RESULT", "Final result", o, c);
        add(ev, o.getJoiningDate(), "JOINING", "Joining date", o, c);
        return ev;
    }

    private static void add(List<CalendarEvent> ev, LocalDateTime d, String type, String label, Opportunity o, String c) {
        if (d != null) ev.add(new CalendarEvent(d.toString(), type, c + " - " + label, o.getId(), c, o.getRole()));
    }

    /** Calendar for a student: events of eligible open opportunities plus everything they applied to. */
    public List<CalendarEvent> calendarFor(Student s) {
        Set<Long> applied = new HashSet<>();
        applications.findByStudentIdOrderByAppliedAtDesc(s.getId()).forEach(a -> applied.add(a.getOpportunity().getId()));
        List<CalendarEvent> out = new ArrayList<>();
        for (Opportunity o : opportunities.findByStatusInOrderByCreatedAtDesc(
                List.of(Enums.OpportunityStatus.PUBLISHED, Enums.OpportunityStatus.CLOSED))) {
            if (applied.contains(o.getId())) out.addAll(events(o));
            else if (eligibility.isEligible(s, o) && registrationOpen(o)) {
                events(o).stream().filter(e -> e.type().equals("DEADLINE") || e.type().equals("PRESENTATION")).forEach(out::add);
            }
        }
        out.sort(Comparator.comparing(CalendarEvent::date));
        return out;
    }

    public List<CalendarEvent> calendarAll() {
        List<CalendarEvent> out = new ArrayList<>();
        for (Opportunity o : opportunities.findByStatusInOrderByCreatedAtDesc(
                List.of(Enums.OpportunityStatus.PUBLISHED, Enums.OpportunityStatus.CLOSED, Enums.OpportunityStatus.SCHEDULED)))
            out.addAll(events(o));
        out.sort(Comparator.comparing(CalendarEvent::date));
        return out;
    }
}
