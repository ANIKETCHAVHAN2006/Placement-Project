package com.pccoe.placement.web;

import com.pccoe.placement.model.CodingTest;
import com.pccoe.placement.security.CurrentUser;
import com.pccoe.placement.service.CodingService;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/** Coding practice and timed coding tests: students at /api/student/coding, placement cell at /api/admin/coding. */
@RestController
public class CodingController {
    private final CodingService coding;
    private final CurrentUser current;

    public CodingController(CodingService coding, CurrentUser current) {
        this.coding = coding;
        this.current = current;
    }

    @GetMapping("/api/student/coding")
    public Map<String, Object> overview() { return coding.overview(current.student()); }

    @GetMapping("/api/student/coding/problems/{id}")
    public Map<String, Object> problem(@PathVariable Long id, @RequestParam(required = false) Long attemptId) {
        return coding.problemForStudent(current.student(), id, attemptId);
    }

    @PostMapping("/api/student/coding/problems/{id}/run")
    public Map<String, Object> run(@PathVariable Long id, @RequestBody CodingService.CodeRequest r) { return coding.run(current.student(), id, r); }

    @PostMapping("/api/student/coding/problems/{id}/submit")
    public Map<String, Object> submit(@PathVariable Long id, @RequestBody CodingService.CodeRequest r) { return coding.submit(current.student(), id, r); }

    @PostMapping("/api/student/coding/tests/{id}/start")
    public Map<String, Object> start(@PathVariable Long id) { return coding.start(current.student(), id); }

    @GetMapping("/api/student/coding/attempts/{id}")
    public Map<String, Object> attempt(@PathVariable Long id) { return coding.attempt(current.student(), id); }

    @PostMapping("/api/student/coding/attempts/{id}/finish")
    public Map<String, Object> finish(@PathVariable Long id) { return coding.finish(current.student(), id); }

    // ---- placement cell

    @GetMapping("/api/admin/coding/problems")
    public Map<String, Object> problems() { return Map.of("problems", coding.adminProblems(), "runner", coding.runnerConfigured()); }

    @GetMapping("/api/admin/coding/problems/{id}")
    public Map<String, Object> adminProblem(@PathVariable Long id) { return coding.adminProblem(id); }

    @PostMapping("/api/admin/coding/problems")
    public Map<String, Object> createProblem(@RequestBody CodingService.ProblemInput in) { return coding.saveProblem(null, in); }

    @PutMapping("/api/admin/coding/problems/{id}")
    public Map<String, Object> updateProblem(@PathVariable Long id, @RequestBody CodingService.ProblemInput in) { return coding.saveProblem(id, in); }

    @PostMapping("/api/admin/coding/problems/{id}/check")
    public Map<String, Object> check(@PathVariable Long id, @RequestBody CodingService.CodeRequest r) { return coding.checkSolution(id, r); }

    @GetMapping("/api/admin/coding/tests")
    public List<Map<String, Object>> tests() { return coding.adminTests(); }

    @PostMapping("/api/admin/coding/tests")
    public CodingTest createTest(@RequestBody CodingService.TestInput in) { return coding.saveTest(null, in); }

    @PutMapping("/api/admin/coding/tests/{id}")
    public CodingTest updateTest(@PathVariable Long id, @RequestBody CodingService.TestInput in) { return coding.saveTest(id, in); }

    @GetMapping("/api/admin/coding/tests/{id}/results")
    public Map<String, Object> results(@PathVariable Long id) { return coding.results(id); }

    @GetMapping("/api/admin/coding/submissions/{id}")
    public Map<String, Object> submission(@PathVariable Long id) { return coding.submissionCode(id); }
}
