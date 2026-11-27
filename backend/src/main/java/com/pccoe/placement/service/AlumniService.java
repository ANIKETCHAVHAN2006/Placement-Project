package com.pccoe.placement.service;

import com.pccoe.placement.model.*;
import com.pccoe.placement.repo.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

/**
 * Alumni referrals: graduated students post openings at their companies; the placement cell approves them;
 * current students ask for a referral and choose whether to share their resume and college email.
 */
@Service
public class AlumniService {
    private final ReferralRepository referrals;
    private final ReferralInterestRepository interests;
    private final StudentRepository students;
    private final DocumentRepository documents;
    private final NotificationService notifications;
    private final AuditService audit;

    public AlumniService(ReferralRepository referrals, ReferralInterestRepository interests, StudentRepository students, DocumentRepository documents,
                         NotificationService notifications, AuditService audit) {
        this.referrals = referrals;
        this.interests = interests;
        this.students = students;
        this.documents = documents;
        this.notifications = notifications;
        this.audit = audit;
    }

    /** Graduated: pass-out year before this year, or this year after June. */
    public static boolean isAlumnus(Student s) {
        if (s.getPassoutYear() == null) return false;
        LocalDate now = LocalDate.now();
        return s.getPassoutYear() < now.getYear() || (s.getPassoutYear() == now.getYear() && now.getMonthValue() >= 7);
    }

    public Map<String, Object> board(Student s) {
        LocalDate today = LocalDate.now();
        Set<Long> mine = new HashSet<>();
        interests.findByStudentId(s.getId()).forEach(i -> mine.add(i.getReferralId()));
        List<Map<String, Object>> open = new ArrayList<>();
        for (Referral r : referrals.findByStatusOrderByCreatedAtDesc("APPROVED")) {
            if (r.getDeadline() != null && r.getDeadline().isBefore(today)) continue;
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("referral", publicView(r));
            m.put("requested", mine.contains(r.getId()));
            open.add(m);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("open", open);
        out.put("isAlumnus", isAlumnus(s));
        if (isAlumnus(s)) {
            List<Map<String, Object>> posted = new ArrayList<>();
            for (Referral r : referrals.findByAlumnusStudentIdOrderByCreatedAtDesc(s.getId())) {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("referral", r);
                m.put("interested", interests.findByReferralIdOrderByCreatedAtAsc(r.getId()));
                posted.add(m);
            }
            out.put("posted", posted);
        }
        return out;
    }

    static Map<String, Object> publicView(Referral r) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", r.getId());
        m.put("companyName", r.getCompanyName());
        m.put("role", r.getRole());
        m.put("location", r.getLocation());
        m.put("description", r.getDescription());
        m.put("link", r.getLink());
        m.put("deadline", r.getDeadline());
        m.put("alumnusName", r.getAlumnusName());
        m.put("alumnusDepartment", r.getAlumnusDepartment());
        m.put("alumnusBatch", r.getAlumnusBatch());
        if (r.isShowEmail()) m.put("alumnusEmail", r.getAlumnusEmail());
        m.put("createdAt", r.getCreatedAt());
        return m;
    }

    public record ReferralInput(String companyName, String role, String location, String description, String link, LocalDate deadline, boolean showEmail) {}

    @Transactional
    public Referral post(Student s, ReferralInput in) {
        if (!isAlumnus(s)) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only alumni (graduated students) can post referrals");
        if (blank(in.companyName()) || blank(in.role()) || blank(in.description())) throw bad("Company, role and description are required");
        if (!blank(in.link()) && !in.link().trim().matches("(?i)https://\\S+")) throw bad("The link must start with https://");
        if (in.deadline() != null && in.deadline().isBefore(LocalDate.now())) throw bad("The deadline is in the past");
        if (referrals.findByAlumnusStudentIdOrderByCreatedAtDesc(s.getId()).stream().filter(r -> r.getStatus().equals("PENDING")).count() >= 5)
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "You have 5 referrals waiting for review");
        Referral r = new Referral();
        r.setAlumnusStudentId(s.getId());
        r.setAlumnusName(s.getName());
        r.setAlumnusDepartment(s.getDepartment());
        r.setAlumnusBatch(s.getPassoutYear());
        r.setAlumnusEmail(s.notificationEmail());
        r.setShowEmail(in.showEmail());
        r.setCompanyName(clip(in.companyName(), 120));
        r.setRole(clip(in.role(), 120));
        r.setLocation(clip(in.location(), 120));
        r.setDescription(clip(in.description(), 3000));
        r.setLink(blank(in.link()) ? null : in.link().trim());
        r.setDeadline(in.deadline());
        audit.logAs(s.getPrn(), "REFERRAL_POSTED", r.getCompanyName() + " - " + r.getRole());
        return referrals.save(r);
    }

    @Transactional
    public Referral close(Student s, Long id) {
        Referral r = referrals.findById(id).filter(x -> x.getAlumnusStudentId().equals(s.getId())).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        r.setStatus("CLOSED");
        return referrals.save(r);
    }

    @Transactional
    public ReferralInterest requestReferral(Student s, Long referralId, String note, boolean shareResume) {
        Referral r = referrals.findById(referralId).filter(x -> x.getStatus().equals("APPROVED")).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (r.getAlumnusStudentId().equals(s.getId())) throw bad("That's your own post");
        if (interests.findByReferralIdAndStudentId(referralId, s.getId()).isPresent()) throw new ResponseStatusException(HttpStatus.CONFLICT, "You already asked for this referral");
        ReferralInterest i = new ReferralInterest();
        i.setReferralId(referralId);
        i.setStudentId(s.getId());
        i.setStudentName(s.getName());
        i.setDepartment(s.getDepartment());
        i.setBatch(s.getPassoutYear());
        i.setCollegeEmail(s.notificationEmail());
        i.setNote(clip(note, 500));
        if (shareResume) {
            List<StudentDocument> resumes = documents.findByStudentIdAndCategory(s.getId(), Enums.DocumentCategory.RESUME);
            StudentDocument d = resumes.stream().filter(StudentDocument::isDefaultResume).findFirst().orElse(resumes.isEmpty() ? null : resumes.get(0));
            if (d == null) throw bad("Upload a resume first, or ask without sharing one");
            i.setResumeDocumentId(d.getId());
            i.setResumeShared(true);
        }
        interests.save(i);
        students.findById(r.getAlumnusStudentId()).ifPresent(a -> notifications.notify(a, Enums.NotificationType.ANNOUNCEMENT,
                s.getName() + " asked for a referral", s.getDepartment() + ", batch " + s.getPassoutYear() + " is interested in " + r.getRole() + " at " + r.getCompanyName() + ".", "/referrals"));
        return i;
    }

    /** Alumnus downloads a resume the student chose to share with this referral. */
    public StudentDocument sharedResume(Student alumnus, Long interestId) {
        ReferralInterest i = interests.findById(interestId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        Referral r = referrals.findById(i.getReferralId()).orElseThrow();
        if (!r.getAlumnusStudentId().equals(alumnus.getId()) || !i.isResumeShared() || i.getResumeDocumentId() == null)
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        audit.logAs(alumnus.getPrn(), "REFERRAL_RESUME_VIEW", "interest #" + interestId);
        return documents.findById(i.getResumeDocumentId()).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    public List<Referral> all() { return referrals.findAllByOrderByCreatedAtDesc(); }

    @Transactional
    public Referral review(Long id, boolean approve, String note, String by) {
        Referral r = referrals.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (!approve && blank(note)) throw bad("Give a reason");
        r.setStatus(approve ? "APPROVED" : "REJECTED");
        r.setReviewNote(clip(note, 1000));
        referrals.save(r);
        students.findById(r.getAlumnusStudentId()).ifPresent(a -> notifications.notify(a, Enums.NotificationType.ANNOUNCEMENT,
                approve ? "Your referral post is live" : "Your referral post wasn't approved",
                approve ? r.getRole() + " at " + r.getCompanyName() + " is now visible to students." : "Note: " + note, "/referrals"));
        audit.logAs(by, approve ? "REFERRAL_APPROVED" : "REFERRAL_REJECTED", r.getCompanyName() + " #" + id);
        return r;
    }

    private static boolean blank(String s) { return s == null || s.isBlank(); }
    private static String clip(String s, int n) { return s == null || s.isBlank() ? null : s.trim().length() > n ? s.trim().substring(0, n) : s.trim(); }
    private static ResponseStatusException bad(String m) { return new ResponseStatusException(HttpStatus.BAD_REQUEST, m); }
}
