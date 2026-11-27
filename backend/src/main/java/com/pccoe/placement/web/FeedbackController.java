package com.pccoe.placement.web;

import com.pccoe.placement.model.DriveFeedback;
import com.pccoe.placement.security.CurrentUser;
import com.pccoe.placement.service.FeedbackService;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/** Company feedback after drives: the public link form, and the placement cell's side. */
@RestController
public class FeedbackController {
    private final FeedbackService feedback;
    private final CurrentUser current;

    public FeedbackController(FeedbackService feedback, CurrentUser current) {
        this.feedback = feedback;
        this.current = current;
    }

    @GetMapping("/api/public/feedback/{token}")
    public Map<String, Object> form(@PathVariable String token) { return feedback.publicForm(token); }

    @PostMapping("/api/public/feedback/{token}")
    public Map<String, Object> submit(@PathVariable String token, @RequestBody DriveFeedback in) { return feedback.submitByLink(token, in); }

    @GetMapping("/api/public/site/testimonials")
    public List<Map<String, Object>> quotes() { return feedback.publicQuotes(); }

    @GetMapping("/api/admin/feedback")
    public Map<String, Object> overview() { return feedback.overview(); }

    @GetMapping("/api/admin/opportunities/{id}/feedback")
    public Map<String, Object> forDrive(@PathVariable Long id) { return feedback.forDriveAdmin(id); }

    public record Ask(String email) {}

    @PostMapping("/api/admin/opportunities/{id}/feedback/request")
    public Map<String, Object> request(@PathVariable Long id, @RequestBody Ask a) { return feedback.request(id, a.email(), current.user()); }

    public record Approve(boolean approve) {}

    @PostMapping("/api/admin/feedback/{id}/quote")
    public DriveFeedback quote(@PathVariable Long id, @RequestBody Approve a) { return feedback.approveQuote(id, a.approve(), current.user()); }
}
