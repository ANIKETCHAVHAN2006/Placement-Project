package com.pccoe.placement.web;

import com.pccoe.placement.security.LoginLimiter;
import com.pccoe.placement.service.RecruiterService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/** Public company sign-up: work email + code, then the placement cell approves the account. */
@RestController
@RequestMapping("/api/public/recruiters")
public class RecruiterSignupController {
    private final RecruiterService recruiters;
    private final LoginLimiter limiter;

    public RecruiterSignupController(RecruiterService recruiters, LoginLimiter limiter) {
        this.recruiters = recruiters;
        this.limiter = limiter;
    }

    @PostMapping("/signup")
    public Map<String, Object> signup(@RequestBody RecruiterService.Signup r, HttpServletRequest req) {
        limiter.check("signup:" + req.getRemoteAddr(), req.getRemoteAddr());
        limiter.failure("signup:" + req.getRemoteAddr(), req.getRemoteAddr()); // at most 5 sign-ups per IP in 15 minutes
        return recruiters.signup(r);
    }

    public record Verify(String email, String code) {}

    @PostMapping("/verify")
    public Map<String, Object> verify(@RequestBody Verify r, HttpServletRequest req) {
        String key = "recruiter-code:" + (r.email() == null ? "" : r.email().toLowerCase());
        limiter.check(key, req.getRemoteAddr());
        try {
            Map<String, Object> out = recruiters.verify(r.email(), r.code());
            limiter.success(key);
            return out;
        } catch (RuntimeException e) {
            limiter.failure(key, req.getRemoteAddr());
            throw e;
        }
    }

    public record Resend(String email) {}

    @PostMapping("/resend")
    public Map<String, Object> resend(@RequestBody Resend r) {
        return recruiters.resend(r.email());
    }
}
