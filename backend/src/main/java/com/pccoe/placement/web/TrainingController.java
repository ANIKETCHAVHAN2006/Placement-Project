package com.pccoe.placement.web;

import com.pccoe.placement.model.TrainingSession;
import com.pccoe.placement.security.CurrentUser;
import com.pccoe.placement.service.TrainingService;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/** Training sessions: staff (admin, coordinators) at /api/staff/training, students at /api/student/training. */
@RestController
public class TrainingController {
    private final TrainingService training;
    private final CurrentUser current;
    private final com.pccoe.placement.service.PolicyService policy;

    public TrainingController(TrainingService training, CurrentUser current, com.pccoe.placement.service.PolicyService policy) {
        this.training = training;
        this.current = current;
        this.policy = policy;
    }

    @GetMapping("/api/staff/training")
    public List<Map<String, Object>> list() { return training.list(); }

    @PostMapping("/api/staff/training")
    public TrainingSession create(@RequestBody TrainingService.SessionInput in) { return training.create(in); }

    @PutMapping("/api/staff/training/{id}")
    public TrainingSession update(@PathVariable Long id, @RequestBody TrainingService.SessionInput in) { return training.update(id, in); }

    @PostMapping("/api/staff/training/{id}/cancel")
    public TrainingSession cancel(@PathVariable Long id) { return training.cancel(id); }

    @GetMapping("/api/staff/training/{id}")
    public Map<String, Object> sheet(@PathVariable Long id) { return training.sheet(id); }

    @GetMapping("/api/staff/training/{id}/live")
    public Map<String, Object> live(@PathVariable Long id) { return training.live(id); }

    public record Mark(String prn) {}

    @PostMapping("/api/staff/training/{id}/mark")
    public Map<String, Object> mark(@PathVariable Long id, @RequestBody Mark m) { return training.markByStaff(id, m.prn()); }

    @DeleteMapping("/api/staff/training/{id}/mark/{studentId}")
    public void unmark(@PathVariable Long id, @PathVariable Long studentId) { training.unmark(id, studentId); }

    @GetMapping("/api/staff/training/report")
    public Map<String, Object> report(@RequestParam(required = false) Integer passoutYear, @RequestParam(required = false) String department) {
        Map<String, Object> m = new java.util.LinkedHashMap<>(training.report(passoutYear, department));
        m.put("requiredPercent", policy.get().trainingMinPercent());
        return m;
    }

    @GetMapping("/api/student/training")
    public Map<String, Object> mine() {
        Map<String, Object> m = new java.util.LinkedHashMap<>(training.mine(current.student()));
        m.put("requiredPercent", policy.get().trainingMinPercent());   // 0 = no minimum
        return m;
    }

    public record Attend(String token, String code) {}

    @PostMapping("/api/student/training/{id}/attend")
    public Map<String, Object> attend(@PathVariable Long id, @RequestBody Attend a) {
        return training.attend(current.student(), id, a.token(), a.code());
    }
}
