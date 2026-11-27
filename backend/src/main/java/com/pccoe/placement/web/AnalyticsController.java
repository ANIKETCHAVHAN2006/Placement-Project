package com.pccoe.placement.web;

import com.pccoe.placement.model.User;
import com.pccoe.placement.security.CurrentUser;
import com.pccoe.placement.service.AnalyticsService;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/** Placement analytics for admins (all data) and coordinators (forced to their own department). */
@RestController
@RequestMapping("/api/analytics")
public class AnalyticsController {
    private final AnalyticsService analytics;
    private final CurrentUser current;

    @org.springframework.beans.factory.annotation.Autowired
    private com.pccoe.placement.security.CollegeScope scope;

    public AnalyticsController(AnalyticsService analytics, CurrentUser current) {
        this.analytics = analytics;
        this.current = current;
    }

    @GetMapping("/overview")
    public Map<String, Object> overview(@RequestParam(required = false) String academicYear,
                                        @RequestParam(required = false) String department,
                                        @RequestParam(required = false) String college,
                                        @RequestParam(required = false) Integer passoutYear,
                                        @RequestParam(required = false) String company,
                                        @RequestParam(required = false) String jobType) {
        User u = current.user();
        String dept = u.getRole() == com.pccoe.placement.model.Enums.Role.COORDINATOR ? u.getDepartment() : department;
        String col = scope.college() != null ? scope.college() : college;
        return analytics.overview(new AnalyticsService.Filter(academicYear, dept, col, passoutYear, company, jobType));
    }

    @GetMapping("/department")
    public Map<String, Object> department(@RequestParam(required = false) String department,
                                          @RequestParam(required = false) String academicYear,
                                          @RequestParam(required = false) Integer passoutYear) {
        User u = current.user();
        String dept = u.getRole() == com.pccoe.placement.model.Enums.Role.COORDINATOR ? u.getDepartment() : department;
        if (dept == null || dept.isBlank()) throw new IllegalArgumentException("department is required");
        return analytics.department(dept, new AnalyticsService.Filter(academicYear, null, scope.college(), passoutYear, null, null));
    }
}
