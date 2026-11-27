package com.pccoe.placement.web;

import com.pccoe.placement.model.*;
import com.pccoe.placement.security.CurrentUser;
import com.pccoe.placement.service.AuditService;
import com.pccoe.placement.service.DocumentService;
import com.pccoe.placement.service.RecruiterService;
import com.pccoe.placement.service.ResumeBookService;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.*;

/** Company (recruiter) portal. Every call is limited to the company the account is linked to. */
@RestController
@RequestMapping("/api/recruiter")
public class RecruiterController {
    private final RecruiterService recruiters;
    private final CurrentUser current;
    private final ResumeBookService resumeBooks;
    private final DocumentService documents;
    private final AuditService audit;

    @org.springframework.beans.factory.annotation.Autowired
    private com.pccoe.placement.service.DrivePlanService drivePlan;

    /** The company's travel details for a campus visit, and the college's room schedule and panels for the day. */
    @GetMapping("/drives/{id}/visit")
    public Map<String, Object> visit(@PathVariable Long id) { return drivePlan.visitForRecruiter(recruiters.ownDrive(current.user(), id)); }

    @PutMapping("/drives/{id}/visit")
    public Map<String, Object> saveVisit(@PathVariable Long id, @RequestBody com.pccoe.placement.model.DriveVisit in) {
        return drivePlan.saveVisitByRecruiter(recruiters.ownDrive(current.user(), id), in, current.user());
    }

    @org.springframework.beans.factory.annotation.Autowired
    private com.pccoe.placement.service.FeedbackService feedbackService;

    @GetMapping("/drives/{id}/feedback")
    public Map<String, Object> feedback(@PathVariable Long id) { return feedbackService.forRecruiter(recruiters.ownDrive(current.user(), id)); }

    @PostMapping("/drives/{id}/feedback")
    public Map<String, Object> sendFeedback(@PathVariable Long id, @RequestBody com.pccoe.placement.model.DriveFeedback in) {
        return feedbackService.submitByRecruiter(recruiters.ownDrive(current.user(), id), in, current.user());
    }

    public record Interviewers(String interviewers) {}

    @PutMapping("/drives/{id}/panels/{panelId}")
    public Map<String, Object> interviewers(@PathVariable Long id, @PathVariable Long panelId, @RequestBody Interviewers in) {
        var o = recruiters.ownDrive(current.user(), id);
        drivePlan.setInterviewers(o, panelId, in.interviewers(), current.user());
        return drivePlan.visitForRecruiter(o);
    }

    public RecruiterController(RecruiterService recruiters, CurrentUser current, ResumeBookService resumeBooks, DocumentService documents, AuditService audit) {
        this.recruiters = recruiters;
        this.current = current;
        this.resumeBooks = resumeBooks;
        this.documents = documents;
        this.audit = audit;
    }

    @GetMapping("/dashboard")
    public Map<String, Object> dashboard() {
        return recruiters.dashboard(current.user());
    }

    @PostMapping("/jnf")
    public Opportunity submit(@RequestBody Opportunity jnf) {
        return recruiters.submitJnf(current.user(), jnf);
    }

    @GetMapping("/drives/{id}")
    public Map<String, Object> drive(@PathVariable Long id) {
        return recruiters.drive(current.user(), id);
    }

    public record StatusUpdate(Enums.ApplicationStatus status, String remarks) {}

    @PutMapping("/applications/{id}")
    public Map<String, Object> setStatus(@PathVariable Long id, @RequestBody StatusUpdate r) {
        Application a = recruiters.setStatus(current.user(), id, r.status(), r.remarks());
        return Map.of("id", a.getId(), "status", a.getStatus());
    }

    public record Bulk(List<Long> ids, Enums.ApplicationStatus status) {}

    @PostMapping("/applications/bulk-status")
    public Map<String, Object> bulk(@RequestBody Bulk r) {
        User u = current.user();
        if (r.ids() == null) return Map.of("updated", 0);
        r.ids().forEach(id -> recruiters.setStatus(u, id, r.status(), null));
        return Map.of("updated", r.ids().size());
    }

    @PostMapping(value = "/drives/{id}/results", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public RecruiterService.ResultImport results(@PathVariable Long id, @RequestParam("file") MultipartFile file) {
        return recruiters.importResults(current.user(), id, file);
    }

    @GetMapping("/drives/{id}/resume-book")
    public ResponseEntity<byte[]> resumeBook(@PathVariable Long id, @RequestParam(required = false) List<Enums.ApplicationStatus> status,
                                             @RequestParam(required = false) List<Long> ids) {
        recruiters.ownDrive(current.user(), id);
        ResumeBookService.Book b = resumeBooks.build(id, status, ids);
        return ResponseEntity.ok()
                .header("Content-Disposition", "attachment; filename=\"" + b.fileName() + "\"")
                .header("X-Resume-Count", String.valueOf(b.resumes()))
                .contentType(MediaType.parseMediaType("application/zip"))
                .body(b.zip());
    }

    @GetMapping("/applications/{id}/resume")
    public ResponseEntity<byte[]> resume(@PathVariable Long id) {
        Application a = recruiters.ownApplication(current.user(), id);
        if (a.getResume() == null) throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND, "No resume");
        audit.log("RECRUITER_RESUME_VIEW", a.getStudent().getPrn());
        return StudentController.fileResponse(a.getResume(), documents.read(a.getResume()), false);
    }
}
