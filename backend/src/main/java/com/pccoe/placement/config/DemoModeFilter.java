package com.pccoe.placement.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

/**
 * Public demo site (APP_DEMO_MODE=true): everyone shares the demo logins, so the few actions that would lock other
 * visitors out or connect real accounts are turned off. Everything else works, and the data is reset every night.
 */
@Component
@ConditionalOnProperty(name = "app.demo-mode", havingValue = "true")
public class DemoModeFilter extends OncePerRequestFilter {
    static final List<String> BLOCKED = List.of(
            "/api/auth/change-password", "/api/auth/mfa/setup", "/api/auth/mfa/recovery-codes", "/api/auth/google/link",
            "/api/auth/sessions/revoke-others", "/api/admin/staff", "/api/admin/mailbox", "/api/admin/data-requests",
            "/api/student/privacy/erasure");

    static boolean blocked(String method, String path) {
        if ("GET".equals(method) || "HEAD".equals(method) || "OPTIONS".equals(method)) return false;
        for (String p : BLOCKED) if (path.equals(p) || path.startsWith(p + "/")) return true;
        return false;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain) throws ServletException, IOException {
        if (blocked(req.getMethod(), req.getRequestURI())) {
            res.setStatus(403);
            res.setContentType("application/json");
            res.getWriter().write("{\"error\":\"This is turned off on the demo site, so visitors don't lock each other out.\"}");
            return;
        }
        chain.doFilter(req, res);
    }
}
