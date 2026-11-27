package com.pccoe.placement.web;

import com.pccoe.placement.model.*;
import com.pccoe.placement.security.CollegeScope;
import com.pccoe.placement.security.CurrentUser;
import com.pccoe.placement.service.AlumniService;
import com.pccoe.placement.service.DocumentService;
import com.pccoe.placement.service.PrivacyService;
import com.pccoe.placement.repo.StudentRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/** Alumni referrals and the student's privacy rights (consent, copy of data, erasure), plus the admin side of both. */
@RestController
public class AlumniPrivacyController {
    private final AlumniService alumni;
    private final PrivacyService privacy;
    private final CurrentUser current;
    private final DocumentService documents;
    private final CollegeScope scope;
    private final StudentRepository students;
    private final ObjectMapper json;

    public AlumniPrivacyController(AlumniService alumni, PrivacyService privacy, CurrentUser current, DocumentService documents,
                                   CollegeScope scope, StudentRepository students, ObjectMapper json) {
        this.alumni = alumni;
        this.privacy = privacy;
        this.current = current;
        this.documents = documents;
        this.scope = scope;
        this.students = students;
        this.json = json.copy().enable(SerializationFeature.INDENT_OUTPUT);
    }

    // ------------------------------------------------------------------ referrals (students/alumni)
    @GetMapping("/api/student/referrals")
    public Map<String, Object> board() { return alumni.board(current.student()); }

    @PostMapping("/api/student/referrals")
    public Referral post(@RequestBody AlumniService.ReferralInput in) { return alumni.post(current.student(), in); }

    @PostMapping("/api/student/referrals/{id}/close")
    public Referral close(@PathVariable Long id) { return alumni.close(current.student(), id); }

    public record Ask(String note, boolean shareResume) {}

    @PostMapping("/api/student/referrals/{id}/request")
    public ReferralInterest ask(@PathVariable Long id, @RequestBody Ask a) { return alumni.requestReferral(current.student(), id, a.note(), a.shareResume()); }

    @GetMapping("/api/student/referrals/interests/{id}/resume")
    public ResponseEntity<byte[]> sharedResume(@PathVariable Long id) {
        StudentDocument d = alumni.sharedResume(current.student(), id);
        return StudentController.fileResponse(d, documents.read(d), false);
    }

    @GetMapping("/api/admin/referrals")
    public List<Referral> allReferrals() { return alumni.all(); }

    public record Review(boolean approve, String note) {}

    @PostMapping("/api/admin/referrals/{id}/review")
    public Referral review(@PathVariable Long id, @RequestBody Review r) { return alumni.review(id, r.approve(), r.note(), current.username()); }

    // ------------------------------------------------------------------ privacy (DPDP)
    @GetMapping("/api/student/privacy")
    public Map<String, Object> privacyStatus() { return privacy.status(current.student()); }

    public record Consent(boolean publicGallery) {}

    @PostMapping("/api/student/privacy/consent")
    public Map<String, Object> consent(@RequestBody Consent c) { return privacy.accept(current.student(), c.publicGallery()); }

    @GetMapping("/api/student/privacy/export")
    public ResponseEntity<byte[]> export() throws Exception {
        Student s = current.student();
        byte[] body = json.writeValueAsBytes(privacy.export(s));
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"placehub-my-data-" + LocalDate.now() + ".json\"")
                .contentType(MediaType.APPLICATION_JSON).body(body);
    }

    public record Erasure(String reason) {}

    @PostMapping("/api/student/privacy/erasure")
    public DataRequest erasure(@RequestBody Erasure e) { return privacy.requestErasure(current.student(), e.reason()); }

    @GetMapping("/api/admin/data-requests")
    public List<DataRequest> requests() {
        return privacy.allRequests().stream().filter(r -> students.findById(r.getStudentId()).map(scope::allows).orElse(true)).toList();
    }

    public record Handle(boolean approve, String response) {}

    @PostMapping("/api/admin/data-requests/{id}")
    public DataRequest handle(@PathVariable Long id, @RequestBody Handle h) {
        privacy.allRequests().stream().filter(r -> r.getId().equals(id)).findFirst()
                .flatMap(r -> students.findById(r.getStudentId())).ifPresent(scope::check);
        return privacy.handle(id, h.approve(), h.response(), current.username());
    }
}
