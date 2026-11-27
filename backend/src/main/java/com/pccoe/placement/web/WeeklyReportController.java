package com.pccoe.placement.web;

import com.pccoe.placement.model.HodContact;
import com.pccoe.placement.model.User;
import com.pccoe.placement.model.WeeklyReportLog;
import com.pccoe.placement.security.CurrentUser;
import com.pccoe.placement.service.WeeklyReportService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

/** The weekly report for heads of department: contacts, preview, send now, and the coordinator's own branch view. */
@RestController
public class WeeklyReportController {
    private final WeeklyReportService reports;
    private final CurrentUser current;

    public WeeklyReportController(WeeklyReportService reports, CurrentUser current) {
        this.reports = reports;
        this.current = current;
    }

    @GetMapping("/api/admin/weekly-report")
    public Map<String, Object> overview() { return Map.of("contacts", reports.contacts(), "log", reports.recent()); }

    @PostMapping("/api/admin/weekly-report/contacts")
    public HodContact add(@RequestBody WeeklyReportService.ContactInput in) { return reports.saveContact(null, in, current.user()); }

    @PutMapping("/api/admin/weekly-report/contacts/{id}")
    public HodContact update(@PathVariable Long id, @RequestBody WeeklyReportService.ContactInput in) { return reports.saveContact(id, in, current.user()); }

    @DeleteMapping("/api/admin/weekly-report/contacts/{id}")
    public Map<String, Object> delete(@PathVariable Long id) { reports.deleteContact(id, current.user()); return Map.of("deleted", id); }

    @PostMapping("/api/admin/weekly-report/contacts/{id}/send")
    public WeeklyReportLog send(@PathVariable Long id) { return reports.sendNow(id, current.user()); }

    @GetMapping("/api/admin/weekly-report/preview")
    public Map<String, Object> preview(@RequestParam String department, @RequestParam(required = false) String college) {
        User u = current.user();
        String c = u.getCollege() != null && !u.getCollege().isBlank() ? u.getCollege() : college;
        return Map.of("html", reports.preview(department, c));
    }

    /** A coordinator sees their own branch's report. */
    @GetMapping("/api/coordinator/weekly-report")
    public Map<String, Object> mine() {
        User u = current.user();
        if (u.getDepartment() == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return Map.of("html", reports.preview(u.getDepartment(), u.getCollege()));
    }

    @GetMapping("/api/admin/weekly-report/departments")
    public List<String> departments() { return PublicController.DEPARTMENTS; }
}
