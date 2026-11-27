package com.pccoe.placement.service;

import com.pccoe.placement.i18n.LocalizedText;
import com.pccoe.placement.i18n.Msg;
import com.pccoe.placement.model.*;
import com.pccoe.placement.repo.ApplicationRepository;
import com.pccoe.placement.repo.DebarmentRepository;
import com.pccoe.placement.repo.StudentRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

/** Debarment list: students blocked from registering for drives, added by hand or automatically for missed drives. */
@Service
public class DebarmentService {
    private final DebarmentRepository debarments;
    private final StudentRepository students;
    private final ApplicationRepository applications;
    private final PolicyService policy;
    private final NotificationService notifications;
    private final AuditService audit;

    public DebarmentService(DebarmentRepository debarments, StudentRepository students, ApplicationRepository applications,
                            PolicyService policy, NotificationService notifications, AuditService audit) {
        this.debarments = debarments;
        this.students = students;
        this.applications = applications;
        this.policy = policy;
        this.notifications = notifications;
        this.audit = audit;
    }

    public List<Debarment> all() { return debarments.findAllByOrderByCreatedAtDesc(); }

    @Transactional
    public Debarment add(String prn, String reason, LocalDateTime until, String by) {
        Student s = students.findByPrnIgnoreCase(prn == null ? "" : prn.trim())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "No student with PRN " + prn));
        if (reason == null || reason.trim().length() < 5) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Write the reason (students see it)");
        if (until != null && until.isBefore(LocalDateTime.now())) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The end date must be in the future");
        if (policy.activeDebarment(s).isPresent()) throw new ResponseStatusException(HttpStatus.CONFLICT, s.getName() + " is already debarred");
        return create(s, reason.trim(), until, by, false);
    }

    private Debarment create(Student s, String reason, LocalDateTime until, String by, boolean automatic) {
        Debarment d = new Debarment();
        d.setStudent(s);
        d.setReason(reason.length() > 1000 ? reason.substring(0, 1000) : reason);
        d.setUntil(until);
        d.setCreatedBy(by);
        d.setAutomatic(automatic);
        debarments.save(d);
        notifications.notify(s, Enums.NotificationType.DEBARMENT,
                LocalizedText.of(Msg.of("debarment.on.title"), Msg.of("seg.text", "text", reason),
                        until == null ? null : Msg.of("seg.until", "until", until.toLocalDate().toString()), Msg.of("seg.contactCell")), "/opportunities");
        audit.logAs(by, "DEBARRED", s.getPrn() + ": " + reason + (until == null ? "" : " (until " + until.toLocalDate() + ")"));
        return d;
    }

    @Transactional
    public Debarment lift(Long id, String reason, String by) {
        Debarment d = debarments.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (reason == null || reason.isBlank()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Give a reason for lifting it");
        if (!d.isActive()) throw new ResponseStatusException(HttpStatus.CONFLICT, "This debarment is not active");
        d.setLiftedAt(LocalDateTime.now());
        d.setLiftedBy(by);
        d.setLiftReason(reason.trim());
        debarments.save(d);
        notifications.notify(d.getStudent(), Enums.NotificationType.DEBARMENT,
                LocalizedText.of(Msg.of("debarment.lifted.title"), Msg.of("debarment.lifted.body")), "/opportunities");
        audit.logAs(by, "DEBARMENT_LIFTED", d.getStudent().getPrn() + " (" + reason.trim() + ")");
        return d;
    }

    /**
     * Called when a student is marked as not having appeared. After the policy's limit of missed drives
     * (counted since their last debarment), the student is debarred automatically for the set number of days.
     */
    @Transactional
    public Optional<Debarment> checkNoShows(Student s) {
        PolicyService.Policy p = policy.get();
        if (p.noShowLimit() <= 0 || policy.activeDebarment(s).isPresent()) return Optional.empty();
        LocalDateTime since = debarments.findByStudent_IdOrderByCreatedAtDesc(s.getId()).stream()
                .map(d -> d.getLiftedAt() != null ? d.getLiftedAt() : d.getCreatedAt()).findFirst().orElse(LocalDateTime.MIN);
        List<Application> missed = applications.findByStudentIdOrderByAppliedAtDesc(s.getId()).stream()
                .filter(a -> Boolean.FALSE.equals(a.getAppeared()) && a.getUpdatedAt() != null && a.getUpdatedAt().isAfter(since)).toList();
        if (missed.size() < p.noShowLimit()) return Optional.empty();
        String drives = missed.stream().map(a -> a.getOpportunity().getCompany().getName()).distinct().limit(4).reduce((x, y) -> x + ", " + y).orElse("");
        return Optional.of(create(s, "Registered but did not appear for " + missed.size() + " drives (" + drives + ").",
                LocalDateTime.now().plusDays(p.noShowDebarDays()), "system", true));
    }
}
