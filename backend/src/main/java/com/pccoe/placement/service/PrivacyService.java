package com.pccoe.placement.service;

import com.pccoe.placement.model.*;
import com.pccoe.placement.repo.*;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.*;

/**
 * Digital Personal Data Protection Act, 2023: privacy notice + consent, the student's right to a copy of their data,
 * the right to erasure (reviewed by the placement cell, since some records must be kept), and routine clean-up of data
 * that is no longer needed.
 */
@Service
public class PrivacyService {
    public static final String NOTICE_VERSION = "2026-11";

    private final StudentRepository students;
    private final UserRepository users;
    private final StudentProfileRepository profiles;
    private final ApplicationRepository applications;
    private final OfferRepository offers;
    private final PlacementRepository placements;
    private final DocumentRepository documents;
    private final NotificationRepository notifications;
    private final NotificationPreferenceRepository prefs;
    private final PushSubscriptionRepository pushSubs;
    private final TicketRepository tickets;
    private final ReferralInterestRepository referralInterests;
    private final InterviewExperienceRepository experiences;
    private final DataRequestRepository requests;
    private final EmailCodeRepository emailCodes;
    private final UserSessionRepository sessions;
    private final StorageService storage;
    private final NotificationService notify;
    private final AuditService audit;

    public PrivacyService(StudentRepository students, UserRepository users, StudentProfileRepository profiles, ApplicationRepository applications,
                          OfferRepository offers, PlacementRepository placements, DocumentRepository documents, NotificationRepository notifications,
                          NotificationPreferenceRepository prefs, PushSubscriptionRepository pushSubs, TicketRepository tickets,
                          ReferralInterestRepository referralInterests, InterviewExperienceRepository experiences, DataRequestRepository requests,
                          EmailCodeRepository emailCodes, UserSessionRepository sessions, StorageService storage, NotificationService notify, AuditService audit) {
        this.students = students;
        this.users = users;
        this.profiles = profiles;
        this.applications = applications;
        this.offers = offers;
        this.placements = placements;
        this.documents = documents;
        this.notifications = notifications;
        this.prefs = prefs;
        this.pushSubs = pushSubs;
        this.tickets = tickets;
        this.referralInterests = referralInterests;
        this.experiences = experiences;
        this.requests = requests;
        this.emailCodes = emailCodes;
        this.sessions = sessions;
        this.storage = storage;
        this.notify = notify;
        this.audit = audit;
    }

    public Map<String, Object> status(Student s) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("version", NOTICE_VERSION);
        m.put("accepted", NOTICE_VERSION.equals(s.getConsentVersion()));
        m.put("consentAt", s.getConsentAt());
        m.put("publicGallery", s.isPublicGalleryConsent());
        m.put("requests", requests.findByStudentIdOrderByCreatedAtDesc(s.getId()));
        return m;
    }

    @Transactional
    public Map<String, Object> accept(Student s, boolean publicGallery) {
        s.setConsentVersion(NOTICE_VERSION);
        s.setConsentAt(LocalDateTime.now());
        s.setPublicGalleryConsent(publicGallery);
        students.save(s);
        audit.logAs(s.getPrn(), "PRIVACY_CONSENT", "notice " + NOTICE_VERSION + (publicGallery ? ", public gallery yes" : ", public gallery no"));
        return status(s);
    }

    /** Everything the portal holds about the student, in one machine-readable file. */
    @Transactional(readOnly = true)
    public Map<String, Object> export(Student s) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("exportedAt", LocalDateTime.now());
        m.put("privacyNoticeVersion", s.getConsentVersion());
        m.put("profileFromErp", s);
        m.put("resumeProfile", profiles.findByStudentId(s.getId()).orElse(null));
        m.put("applications", applications.findByStudentIdOrderByAppliedAtDesc(s.getId()).stream().map(a -> {
            Map<String, Object> x = new LinkedHashMap<>();
            x.put("company", a.getOpportunity().getCompany().getName());
            x.put("role", a.getOpportunity().getRole());
            x.put("status", a.getStatus());
            x.put("appliedAt", a.getAppliedAt());
            x.put("answers", a.getAnswers());
            x.put("checkedInAt", a.getCheckedInAt());
            return x;
        }).toList());
        m.put("offers", offers.findByStudent_IdOrderByIssuedAtDesc(s.getId()));
        m.put("placements", placements.findByStudent_IdOrderByCreatedAtDesc(s.getId()));
        m.put("documents", documents.findByStudentIdOrderByUploadedAtDesc(s.getId()).stream()
                .map(d -> Map.of("label", String.valueOf(d.getLabel()), "type", String.valueOf(d.getDocType()), "file", String.valueOf(d.getFileName()), "uploadedAt", String.valueOf(d.getUploadedAt()))).toList());
        m.put("notifications", notifications.findTop100ByStudentIdOrderByCreatedAtDesc(s.getId()));
        m.put("notificationSettings", prefs.findByStudentId(s.getId()).orElse(null));
        m.put("helpDeskQueries", tickets.findByStudentIdOrderByUpdatedAtDesc(s.getId()));
        m.put("interviewExperiences", experiences.findByStudentIdOrderByCreatedAtDesc(s.getId()));
        m.put("referralRequests", referralInterests.findByStudentId(s.getId()));
        m.put("pushDevices", pushSubs.findByStudentId(s.getId()).size());
        audit.logAs(s.getPrn(), "PRIVACY_EXPORT", "");
        return m;
    }

    @Transactional
    public DataRequest requestErasure(Student s, String reason) {
        if (requests.findByStudentIdOrderByCreatedAtDesc(s.getId()).stream().anyMatch(r -> r.getStatus().equals("PENDING")))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "You already have a request waiting");
        DataRequest r = new DataRequest();
        r.setStudentId(s.getId());
        r.setStudentName(s.getName());
        r.setPrn(s.getPrn());
        r.setType("DELETE");
        r.setReason(reason == null ? null : reason.trim().length() > 1000 ? reason.trim().substring(0, 1000) : reason.trim());
        audit.logAs(s.getPrn(), "PRIVACY_ERASURE_REQUEST", "");
        return requests.save(r);
    }

    public List<DataRequest> allRequests() { return requests.findAllByOrderByCreatedAtDesc(); }

    @Transactional
    public DataRequest handle(Long id, boolean approve, String response, String by) {
        DataRequest r = requests.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (!r.getStatus().equals("PENDING")) throw new ResponseStatusException(HttpStatus.CONFLICT, "Already handled");
        if (!approve && (response == null || response.isBlank())) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Explain why (e.g. records the college must keep)");
        r.setStatus(approve ? "DONE" : "REJECTED");
        r.setResponse(response);
        r.setHandledBy(by);
        r.setHandledAt(LocalDateTime.now());
        requests.save(r);
        Student s = students.findById(r.getStudentId()).orElse(null);
        if (s != null) {
            if (approve) erase(s, by);
            else notify.notify(s, Enums.NotificationType.HELPDESK, "Your data deletion request", "The placement cell responded: " + response, "/privacy");
        }
        return r;
    }

    /**
     * Erases personal data and keeps only anonymous records needed for statistics (branch, batch, company, package).
     * The login is disabled. Signing in again with the ERP would start a fresh, empty account.
     */
    @Transactional
    public void erase(Student s, String by) {
        Long id = s.getId();
        for (StudentDocument d : documents.findByStudentIdOrderByUploadedAtDesc(id)) {
            try { storage.deletePrivate(d.getStorageKey()); } catch (Exception ignored) { }
            applications.findByStudentIdOrderByAppliedAtDesc(id).stream().filter(a -> a.getResume() != null && a.getResume().getId().equals(d.getId()))
                    .forEach(a -> { a.setResume(null); applications.save(a); });
            documents.delete(d);
        }
        profiles.findByStudentId(id).ifPresent(profiles::delete);
        prefs.findByStudentId(id).ifPresent(prefs::delete);
        pushSubs.deleteAll(pushSubs.findByStudentId(id));
        notifications.deleteAll(notifications.findTop100ByStudentIdOrderByCreatedAtDesc(id));
        referralInterests.deleteAll(referralInterests.findByStudentId(id));
        for (Application a : applications.findByStudentIdOrderByAppliedAtDesc(id)) { a.setAnswers(new LinkedHashMap<>()); a.setRemarks(null); applications.save(a); }
        for (Offer o : offers.findByStudent_IdOrderByIssuedAtDesc(id)) {
            if (o.getLetterStorageKey() != null) { try { storage.deletePrivate(o.getLetterStorageKey()); } catch (Exception ignored) { } o.setLetterStorageKey(null); }
            o.setResponseNote(null);
            offers.save(o);
        }
        for (Placement p : placements.findByStudent_IdOrderByCreatedAtDesc(id)) { p.setStudentName("Former student"); p.setPrn(null); p.setShowInGallery(false); placements.save(p); }
        for (Ticket t : tickets.findByStudentIdOrderByUpdatedAtDesc(id)) { t.setStudentName("Former student"); t.setStudentPrn(null); t.setSubject("(erased)"); tickets.save(t); }
        for (InterviewExperience e : experiences.findByStudentIdOrderByCreatedAtDesc(id)) { e.setAuthorName("A PCCOE alumnus"); e.setAnonymous(true); experiences.save(e); }
        users.findAll().stream().filter(u -> u.getStudent() != null && u.getStudent().getId().equals(id)).forEach(u -> {
            u.setActive(false);
            u.setUsername("erased-" + u.getId());
            u.setEmail(null);
            u.setGoogleSub(null);
            u.setDisplayName("Former student");
            users.save(u);
            sessions.findByUserIdAndRevokedFalseOrderByLastSeenAtDesc(u.getId()).forEach(x -> { x.setRevoked(true); x.setRevokedReason("data erased"); sessions.save(x); });
        });
        String prn = s.getPrn();
        s.setName("Former student");
        s.setPrn("ERASED-" + id);
        s.setEmail(null);
        s.setMobile(null);
        s.setCollegeEmail(null);
        s.setPhotoUrl(null);
        s.setGender(null);
        s.setPublicGalleryConsent(false);
        students.save(s);
        audit.logAs(by, "PRIVACY_ERASED", "student #" + id + " (was " + prn.substring(0, Math.min(4, prn.length())) + "…)");
    }

    /** Daily clean-up of data that has served its purpose. */
    @Scheduled(cron = "0 30 3 * * *")
    @Transactional
    public void retention() {
        LocalDateTime now = LocalDateTime.now();
        emailCodes.findAll().stream().filter(c -> c.getCreatedAt() != null && c.getCreatedAt().isBefore(now.minusDays(30))).forEach(emailCodes::delete);
        sessions.findAll().stream().filter(x -> x.getLastSeenAt() != null && x.getLastSeenAt().isBefore(now.minusDays(90))).forEach(sessions::delete);
        notifications.findAll().stream().filter(n -> n.getCreatedAt() != null && n.getCreatedAt().isBefore(now.minusDays(400))).forEach(notifications::delete);
    }
}
