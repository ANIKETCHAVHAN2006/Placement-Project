package com.pccoe.placement.web;

import com.pccoe.placement.model.*;
import com.pccoe.placement.security.CurrentUser;
import com.pccoe.placement.service.HelpDeskService;
import com.pccoe.placement.service.PrepService;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

/** Preparation hub and help desk, for students (/api/student), the placement cell (/api/admin/prep) and staff (/api/staff/helpdesk). */
@RestController
public class PrepHelpController {
    private final PrepService prep;
    private final HelpDeskService help;
    private final CurrentUser current;

    public PrepHelpController(PrepService prep, HelpDeskService help, CurrentUser current) {
        this.prep = prep;
        this.help = help;
        this.current = current;
    }

    // ------------------------------------------------------------------ student: prep
    @GetMapping("/api/student/prep")
    public Map<String, Object> hub() { return prep.hub(current.student()); }

    @GetMapping("/api/student/prep/resources/{id}/file")
    public ResponseEntity<byte[]> resourceFile(@PathVariable Long id) {
        PrepResource r = prep.resource(id);
        return StudentController.fileResponse(r.getFileName(), r.getContentType(), prep.file(r), false);
    }

    @PostMapping("/api/student/prep/tests/{id}/start")
    public Map<String, Object> start(@PathVariable Long id) { return prep.start(current.student(), id); }

    public record Answers(Map<String, String> answers) {}

    @PutMapping("/api/student/prep/attempts/{id}")
    public Map<String, Object> progress(@PathVariable Long id, @RequestBody Answers a) { prep.saveProgress(current.student(), id, a.answers()); return Map.of("ok", true); }

    @PostMapping("/api/student/prep/attempts/{id}/submit")
    public Map<String, Object> submit(@PathVariable Long id, @RequestBody Answers a) { return prep.submit(current.student(), id, a.answers()); }

    @PostMapping("/api/student/prep/experiences")
    public InterviewExperience share(@RequestBody PrepService.ExperienceInput in) { return prep.submitExperience(current.student(), in); }

    // ------------------------------------------------------------------ student: help desk
    @GetMapping("/api/student/tickets")
    public List<Ticket> myTickets() { return help.forStudent(current.student()); }

    public record NewTicket(String subject, String category, String body) {}

    @PostMapping("/api/student/tickets")
    public Map<String, Object> openTicket(@RequestBody NewTicket t) { return help.open(current.student(), t.subject(), t.category(), t.body()); }

    @GetMapping("/api/student/tickets/{id}")
    public Map<String, Object> myTicket(@PathVariable Long id) { return help.thread(help.ownTicket(current.student(), id)); }

    public record Body(String body, boolean close) {}

    @PostMapping("/api/student/tickets/{id}/messages")
    public Map<String, Object> reply(@PathVariable Long id, @RequestBody Body b) { return help.studentReply(current.student(), id, b.body()); }

    @PostMapping("/api/student/tickets/{id}/close")
    public Ticket close(@PathVariable Long id) { return help.setStatus(help.ownTicket(current.student(), id), "CLOSED"); }

    // ------------------------------------------------------------------ staff: help desk (admin + coordinators)
    @GetMapping("/api/staff/helpdesk")
    public List<Ticket> queue(@RequestParam(required = false) String status) {
        return help.forStaff(current.user(), status).stream().filter(t -> students.findById(t.getStudentId()).map(scope::allows).orElse(true)).toList();
    }

    @org.springframework.beans.factory.annotation.Autowired
    private com.pccoe.placement.security.CollegeScope scope;
    @org.springframework.beans.factory.annotation.Autowired
    private com.pccoe.placement.repo.StudentRepository students;

    private Ticket scopedTicket(Long id) {
        Ticket t = help.staffTicket(current.user(), id);
        students.findById(t.getStudentId()).ifPresent(scope::check);
        return t;
    }

    @GetMapping("/api/staff/helpdesk/{id}")
    public Map<String, Object> staffThread(@PathVariable Long id) { return help.thread(scopedTicket(id)); }

    @PostMapping("/api/staff/helpdesk/{id}/messages")
    public Map<String, Object> staffReply(@PathVariable Long id, @RequestBody Body b) { scopedTicket(id); return help.staffReply(current.user(), id, b.body(), b.close()); }

    public record Status(String status) {}

    @PostMapping("/api/staff/helpdesk/{id}/status")
    public Ticket staffStatus(@PathVariable Long id, @RequestBody Status s) { return help.setStatus(scopedTicket(id), s.status()); }

    // ------------------------------------------------------------------ admin: prep content
    @GetMapping("/api/admin/prep")
    public Map<String, Object> adminPrep() {
        return Map.of("resources", prep.allResources(), "tests", prep.allTests(), "experiences", prep.allExperiences());
    }

    @PostMapping(value = "/api/admin/prep/resources", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public PrepResource addResource(@RequestParam String title, @RequestParam(defaultValue = "NOTES") String kind,
                                    @RequestParam(required = false) String companyName, @RequestParam(required = false) String description,
                                    @RequestParam(required = false) String link, @RequestParam(required = false) String year,
                                    @RequestParam(required = false) MultipartFile file) {
        return prep.addResource(title, kind, companyName, description, link, year, file, current.username());
    }

    @DeleteMapping("/api/admin/prep/resources/{id}")
    public Map<String, Object> deleteResource(@PathVariable Long id) { prep.deleteResource(id, current.username()); return Map.of("deleted", id); }

    @GetMapping("/api/admin/prep/tests/{id}")
    public Map<String, Object> test(@PathVariable Long id) { return prep.testForAdmin(id); }

    @PostMapping("/api/admin/prep/tests")
    public MockTest createTest(@RequestBody PrepService.TestInput in) { return prep.saveTest(null, in, current.username()); }

    @PutMapping("/api/admin/prep/tests/{id}")
    public MockTest updateTest(@PathVariable Long id, @RequestBody PrepService.TestInput in) { return prep.saveTest(id, in, current.username()); }

    @DeleteMapping("/api/admin/prep/tests/{id}")
    public Map<String, Object> deleteTest(@PathVariable Long id) { prep.deleteTest(id, current.username()); return Map.of("deleted", id); }

    public record Review(boolean approve, String note) {}

    @PostMapping("/api/admin/prep/experiences/{id}/review")
    public InterviewExperience review(@PathVariable Long id, @RequestBody Review r) { return prep.review(id, r.approve(), r.note(), current.username()); }
}
