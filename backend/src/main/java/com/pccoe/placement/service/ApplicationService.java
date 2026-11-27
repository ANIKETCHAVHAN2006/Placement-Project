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
public class ApplicationService {
    private final ApplicationRepository applications;
    private final DocumentRepository documents;
    private final OpportunityService opportunityService;
    private final EligibilityService eligibility;
    private final NotificationService notifications;
    private final PlacementService placementService;
    private final AuditService audit;
    @org.springframework.beans.factory.annotation.Autowired
    private OfferService offers;
    @org.springframework.beans.factory.annotation.Autowired
    private com.pccoe.placement.repo.InterviewSlotRepository slotRepo;
    @org.springframework.beans.factory.annotation.Autowired
    private DebarmentService debarments;
    @org.springframework.beans.factory.annotation.Autowired @org.springframework.context.annotation.Lazy
    private DrivePlanService drivePlan;

    public ApplicationService(ApplicationRepository applications, DocumentRepository documents,
                              OpportunityService opportunityService, EligibilityService eligibility,
                              NotificationService notifications, PlacementService placementService,
                              AuditService audit) {
        this.applications = applications;
        this.documents = documents;
        this.opportunityService = opportunityService;
        this.eligibility = eligibility;
        this.notifications = notifications;
        this.placementService = placementService;
        this.audit = audit;
    }

    @Transactional
    public Application apply(Student s, Long opportunityId, Long resumeId) {
        return apply(s, opportunityId, resumeId, null);
    }

    /**
     * Checks a student's answers against the drive's registration form. Returns the cleaned answers
     * (only known question ids, trimmed) or throws 400 with a message naming the first problem.
     */
    static Map<String, String> validateAnswers(List<RegistrationQuestion> questions, Map<String, String> given) {
        Map<String, String> in = given == null ? Map.of() : given;
        Map<String, String> out = new LinkedHashMap<>();
        for (RegistrationQuestion q : questions) {
            String v = in.get(q.id());
            v = v == null ? "" : v.trim();
            if (v.isEmpty()) {
                if (q.required()) throw bad("Please answer: " + q.label());
                continue;
            }
            int max = "LONG_TEXT".equals(q.type()) ? 3000 : 500;
            if (v.length() > max) throw bad("Answer is too long: " + q.label());
            switch (q.type()) {
                case "NUMBER" -> {
                    try { Double.parseDouble(v); } catch (NumberFormatException e) { throw bad("Enter a number for: " + q.label()); }
                }
                case "YES_NO" -> {
                    if (!v.equals("Yes") && !v.equals("No")) throw bad("Choose Yes or No for: " + q.label());
                }
                case "CHOICE" -> {
                    if (q.options() == null || !q.options().contains(v)) throw bad("Choose one of the options for: " + q.label());
                }
                case "LINK" -> {
                    if (!v.matches("(?i)https://[^\\s]+")) throw bad("Enter a full link starting with https:// for: " + q.label());
                }
                case "DATE" -> {
                    try { java.time.LocalDate.parse(v); } catch (Exception e) { throw bad("Enter a valid date for: " + q.label()); }
                }
                default -> { }
            }
            out.put(q.id(), v);
        }
        return out;
    }

    private static ResponseStatusException bad(String m) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, m);
    }

    @Transactional
    public Application apply(Student s, Long opportunityId, Long resumeId, Map<String, String> answers) {
        Opportunity o = opportunityService.get(opportunityId);
        if (!opportunityService.registrationOpen(o))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Registration is not open for this opportunity");
        if (applications.existsByStudentIdAndOpportunityId(s.getId(), opportunityId))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "You have already registered");
        EligibilityService.Result r = eligibility.evaluate(s, o);
        if (!r.eligible())
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Not eligible: " + String.join("; ", r.reasons()));

        Map<String, String> cleanAnswers = validateAnswers(o.getRegistrationQuestions(), answers);

        StudentDocument resume;
        if (resumeId != null) {
            resume = documents.findByIdAndStudentId(resumeId, s.getId())
                    .filter(d -> d.getCategory() == Enums.DocumentCategory.RESUME)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Resume not found"));
        } else {
            List<StudentDocument> resumes = documents.findByStudentIdAndCategory(s.getId(), Enums.DocumentCategory.RESUME);
            resume = resumes.stream().filter(StudentDocument::isDefaultResume).findFirst()
                    .orElse(resumes.isEmpty() ? null : resumes.get(0));
            if (resume == null)
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Upload a resume in My Documents before registering");
        }

        Application a = new Application();
        a.setStudent(s);
        a.setOpportunity(o);
        a.setResume(resume);
        a.setAnswers(cleanAnswers);
        a.setStatus(Enums.ApplicationStatus.REGISTERED);
        a.setAppliedAt(LocalDateTime.now());
        applications.save(a);
        notifications.notify(s, Enums.NotificationType.STATUS_UPDATE,
                LocalizedText.of(Msg.of("registered.title", "company", o.getCompany().getName()),
                        Msg.of("registered.body", "role", o.getRole(), "resume", resume.getLabel())),
                "/applications");
        return a;
    }

    public List<Map<String, Object>> forStudent(Student s) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (Application a : applications.findByStudentIdOrderByAppliedAtDesc(s.getId())) out.add(view(a));
        return out;
    }

    public Map<String, Object> view(Application a) {
        Opportunity o = a.getOpportunity();
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", a.getId());
        m.put("status", a.getStatus());
        m.put("appliedAt", a.getAppliedAt());
        m.put("updatedAt", a.getUpdatedAt());
        m.put("remarks", a.getRemarks());
        m.put("appeared", a.getAppeared());
        m.put("resume", a.getResume() == null ? null : Map.of("id", a.getResume().getId(), "label", a.getResume().getLabel()));
        m.put("answers", a.getAnswers());
        m.put("checkedInAt", a.getCheckedInAt());
        m.put("slotId", a.getSlotId());
        m.put("panel", drivePlan == null ? null : drivePlan.panelForStudent(a));
        m.put("slotsOpen", slotRepo != null && slotRepo.findByOpportunityIdOrderByStartsAtAsc(o.getId()).stream().anyMatch(x -> x.getRound() == a.getStatus()));
        m.put("opportunity", o);
        m.put("testDate", firstNonNull(o.getAptitudeTestDate(), o.getTechnicalTestDate()));
        m.put("interviewDate", firstNonNull(o.getTechnicalInterviewDate(), o.getHrInterviewDate()));
        return m;
    }

    public Map<String, Object> adminView(Application a) {
        Map<String, Object> m = view(a);
        Student s = a.getStudent();
        Map<String, Object> st = new LinkedHashMap<>();
        st.put("id", s.getId());
        st.put("prn", s.getPrn());
        st.put("name", s.getName());
        st.put("department", s.getDepartment());
        st.put("college", s.getCollege());
        st.put("cgpa", s.getCgpa());
        st.put("email", s.getCollegeEmail() != null ? s.getCollegeEmail() : s.getEmail());
        st.put("mobile", s.getMobile());
        st.put("course", s.getCourse());
        st.put("percentage", s.getPercentage());
        st.put("activeBacklogs", s.getActiveBacklogs());
        st.put("totalBacklogs", s.getTotalBacklogs());
        st.put("passoutYear", s.getPassoutYear());
        m.put("student", st);
        m.remove("opportunity");
        return m;
    }

    @Transactional
    public Application updateStatus(Long applicationId, Enums.ApplicationStatus status, String remarks, Boolean appeared) {
        Application a = applications.findById(applicationId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Application not found"));
        Enums.ApplicationStatus old = a.getStatus();
        if (status != null) a.setStatus(status);
        if (remarks != null) a.setRemarks(remarks);
        boolean newNoShow = Boolean.FALSE.equals(appeared) && !Boolean.FALSE.equals(a.getAppeared());
        if (appeared != null) a.setAppeared(appeared);
        a.setUpdatedAt(LocalDateTime.now());
        applications.save(a);
        if (newNoShow && debarments != null) debarments.checkNoShows(a.getStudent());

        if (status != null && status != old) {
            Opportunity o = a.getOpportunity();
            String company = o.getCompany().getName();
            Enums.NotificationType type = switch (status) {
                case SHORTLISTED -> Enums.NotificationType.SHORTLISTED;
                case TEST -> Enums.NotificationType.TEST_SCHEDULED;
                case TECHNICAL_INTERVIEW, HR_INTERVIEW -> Enums.NotificationType.INTERVIEW_SCHEDULED;
                case SELECTED -> Enums.NotificationType.SELECTED;
                case REJECTED -> Enums.NotificationType.REJECTED;
                case JOINED -> Enums.NotificationType.JOINING;
                default -> Enums.NotificationType.STATUS_UPDATE;
            };
            String label = status.name().replace('_', ' ').toLowerCase(Locale.ROOT);
            if (status == Enums.ApplicationStatus.SELECTED || status == Enums.ApplicationStatus.JOINED) {
                // The offer carries its own notification; the placement is recorded when the offer is accepted.
                Offer offer = offers.issue(a);
                if (status == Enums.ApplicationStatus.JOINED && offer.getStatus() == Enums.OfferStatus.PENDING)
                    offers.recordResponse(offer.getId(), true, "Marked as joined by the placement cell", "placement cell");
            } else {
                notifications.notify(a.getStudent(), type,
                        LocalizedText.of(Msg.of("status.title", "company", company, "status", "@status." + status.name()),
                                Msg.of("status.body", "role", o.getRole(), "status", "@status." + status.name()),
                                remarks != null && !remarks.isBlank() ? Msg.of("seg.note", "note", remarks) : null),
                        "/applications");
            }
            audit.log("APPLICATION_STATUS", "#" + applicationId + " " + a.getStudent().getPrn() + " " + old + " -> " + status);
        }
        return a;
    }

    public List<Map<String, Object>> forOpportunityScoped(Long opportunityId, java.util.function.Predicate<Student> allowed) {
        return applications.findByOpportunityIdOrderByAppliedAtAsc(opportunityId).stream().filter(a -> allowed.test(a.getStudent())).map(this::adminView).toList();
    }

    public List<Map<String, Object>> forOpportunity(Long opportunityId) {
        return applications.findByOpportunityIdOrderByAppliedAtAsc(opportunityId).stream().map(this::adminView).toList();
    }

    private static LocalDateTime firstNonNull(LocalDateTime a, LocalDateTime b) {
        return a != null ? a : b;
    }
}
