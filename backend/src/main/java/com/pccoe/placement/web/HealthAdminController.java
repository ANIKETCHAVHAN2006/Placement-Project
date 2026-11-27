package com.pccoe.placement.web;

import com.pccoe.placement.monitor.HealthMonitor;
import com.pccoe.placement.security.CurrentUser;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.Map;

/** Admin: System health page (the checks behind the alert emails). */
@RestController
@RequestMapping("/api/admin/health")
public class HealthAdminController {
    private final HealthMonitor monitor;
    private final CurrentUser current;

    public HealthAdminController(HealthMonitor monitor, CurrentUser current) {
        this.monitor = monitor;
        this.current = current;
    }

    @GetMapping
    public Map<String, Object> status() {
        if (monitor.lastRun() == null) monitor.run();
        return body();
    }

    @PostMapping("/run")
    public Map<String, Object> runNow() {
        monitor.run();
        return body();
    }

    @PostMapping("/test-alert")
    public Map<String, Object> testAlert() {
        int sent = monitor.send("[PlaceHub] Test alert", "This is a test of PlaceHub's problem alerts, sent by " + current.username()
                + ". If you got it, alerts reach you.");
        return Map.of("sent", sent, "recipients", monitor.recipients());
    }

    private Map<String, Object> body() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("checks", monitor.current());
        m.put("lastRun", monitor.lastRun());
        m.put("recipients", monitor.recipients());
        return m;
    }
}
