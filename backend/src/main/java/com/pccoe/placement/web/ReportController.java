package com.pccoe.placement.web;

import com.pccoe.placement.model.User;
import com.pccoe.placement.security.CollegeScope;
import com.pccoe.placement.security.CurrentUser;
import com.pccoe.placement.service.AuditService;
import com.pccoe.placement.service.ReportService;
import com.pccoe.placement.service.StaffService;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/** NIRF / NAAC reports, college comparison and staff accounts (admin). College-limited admins only get their college. */
@RestController
@RequestMapping("/api/admin")
public class ReportController {
    private final ReportService reports;
    private final StaffService staff;
    private final CollegeScope scope;
    private final CurrentUser current;
    private final AuditService audit;

    public ReportController(ReportService reports, StaffService staff, CollegeScope scope, CurrentUser current, AuditService audit) {
        this.reports = reports;
        this.staff = staff;
        this.scope = scope;
        this.current = current;
        this.audit = audit;
    }

    private String college(String requested) { return scope.college() != null ? scope.college() : requested; }

    @GetMapping("/reports/batches")
    public Map<String, Object> batches() { return Map.of("batches", reports.batches(), "collegeScope", scope.college() == null ? "" : scope.college()); }

    @GetMapping("/reports/nirf")
    public Map<String, Object> nirf(@RequestParam int batch, @RequestParam(required = false) String college) {
        audit.log("REPORT_NIRF", batch + " " + college(college));
        return reports.nirf(batch, college(college));
    }

    @GetMapping("/reports/naac")
    public Map<String, Object> naac(@RequestParam int batch, @RequestParam(required = false) String college) {
        audit.log("REPORT_NAAC", batch + " " + college(college));
        return reports.naac(batch, college(college));
    }

    @GetMapping("/reports/colleges")
    public List<Map<String, Object>> colleges(@RequestParam int batch) {
        scope.requireGroup();
        return reports.colleges(batch);
    }

    // ------------------------------------------------------------------ staff accounts (group admins only)
    @GetMapping("/staff")
    public List<Map<String, Object>> staffList() { scope.requireGroup(); return staff.list(); }

    @PostMapping("/staff")
    public Map<String, Object> createStaff(@RequestBody StaffService.NewStaff n) { scope.requireGroup(); return staff.create(n, current.username()); }

    @PostMapping("/staff/{id}/reset-mfa")
    public Map<String, Object> resetMfa(@PathVariable Long id) { scope.requireGroup(); staff.resetMfa(id, current.username()); return Map.of("ok", true); }

    public record Active(boolean active) {}

    @PostMapping("/staff/{id}/active")
    public Map<String, Object> active(@PathVariable Long id, @RequestBody Active a) {
        scope.requireGroup();
        User me = current.user();
        staff.setActive(id, a.active(), me.getUsername(), me.getId());
        return Map.of("ok", true);
    }
}
