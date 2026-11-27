package com.pccoe.placement.web;

import com.pccoe.placement.model.RecruiterEnquiry;
import com.pccoe.placement.model.Student;
import com.pccoe.placement.repo.StudentRepository;
import com.pccoe.placement.security.CurrentUser;
import com.pccoe.placement.service.PublicSiteService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Duration;
import java.util.List;
import java.util.Map;

/** Public website data (no login) plus the student's consent switch and the admin enquiry inbox. */
@RestController
public class PublicSiteController {
    private final PublicSiteService site;
    private final CurrentUser current;
    private final StudentRepository students;

    public PublicSiteController(PublicSiteService site, CurrentUser current, StudentRepository students) {
        this.site = site;
        this.current = current;
        this.students = students;
    }

    @GetMapping("/api/public/site/record")
    public ResponseEntity<Map<String, Object>> record(@RequestParam(required = false) Integer batch) {
        return ResponseEntity.ok().cacheControl(CacheControl.maxAge(Duration.ofMinutes(5)).cachePublic()).body(site.record(batch));
    }

    @GetMapping("/api/public/site/recruiters")
    public ResponseEntity<List<Map<String, Object>>> recruiters() {
        return ResponseEntity.ok().cacheControl(CacheControl.maxAge(Duration.ofMinutes(5)).cachePublic()).body(site.recruiters());
    }

    @GetMapping("/api/public/site/gallery")
    public List<Map<String, Object>> gallery() { return site.gallery(); }

    @PostMapping("/api/public/site/enquiry")
    public Map<String, Object> enquiry(@RequestBody PublicSiteService.Enquiry e, HttpServletRequest req) { return site.enquiry(e, req.getRemoteAddr()); }

    // student consent
    @GetMapping("/api/student/gallery-consent")
    public Map<String, Object> consent() { return Map.of("consent", current.student().isPublicGalleryConsent()); }

    public record Consent(boolean consent) {}

    @PutMapping("/api/student/gallery-consent")
    public Map<String, Object> setConsent(@RequestBody Consent c) {
        Student s = current.student();
        s.setPublicGalleryConsent(c.consent());
        students.save(s);
        return Map.of("consent", s.isPublicGalleryConsent());
    }

    // admin enquiry inbox
    @GetMapping("/api/admin/enquiries")
    public List<RecruiterEnquiry> enquiries() { return site.allEnquiries(); }

    public record EnquiryUpdate(String status, String note) {}

    @PostMapping("/api/admin/enquiries/{id}")
    public RecruiterEnquiry update(@PathVariable Long id, @RequestBody EnquiryUpdate u) { return site.updateEnquiry(id, u.status(), u.note(), current.username()); }
}
