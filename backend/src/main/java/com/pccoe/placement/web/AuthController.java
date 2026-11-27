package com.pccoe.placement.web;

import com.pccoe.placement.model.User;
import com.pccoe.placement.model.UserSession;
import com.pccoe.placement.security.AuthUser;
import com.pccoe.placement.security.CurrentUser;
import com.pccoe.placement.security.SessionService;
import com.pccoe.placement.service.AuditService;
import com.pccoe.placement.service.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.*;

/**
 * Sign-in endpoints. When a sign-in completes, the session token is set as an httpOnly SameSite=Strict cookie
 * and is never returned in the response body, so page scripts cannot read it.
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final AuthService auth;
    private final CurrentUser currentUser;
    private final SessionService sessions;
    private final AuditService audit;

    public AuthController(AuthService auth, CurrentUser currentUser, SessionService sessions, AuditService audit) {
        this.auth = auth;
        this.currentUser = currentUser;
        this.sessions = sessions;
        this.audit = audit;
    }

    private ResponseEntity<Map<String, Object>> respond(AuthService.Result r, HttpServletRequest req) {
        if (r.user() == null) return ResponseEntity.ok(r.body());
        SessionService.Started s = sessions.start(r.user(), r.method(), req);
        auth.recordLogin(r.user(), r.method(), req.getRemoteAddr());
        Map<String, Object> body = new LinkedHashMap<>(r.body());
        body.put("user", auth.me(r.user()));
        return ResponseEntity.ok().header(HttpHeaders.SET_COOKIE, s.cookie().toString()).body(body);
    }

    public record StudentLogin(String prn, String password) {}
    public record StaffLogin(String username, String password) {}
    public record SendCode(String verificationToken, String email) {}
    public record VerifyCode(String verificationToken, String email, String code) {}
    public record GoogleCredential(String credential) {}
    public record GoogleVerify(String verificationToken, String credential) {}
    public record MfaCode(String mfaToken, String code, String recoveryCode) {}
    public record Code(String code) {}
    public record ChangePassword(String currentPassword, String newPassword) {}

    // ------------------------------------------------------------------ sign-in steps

    @PostMapping("/student-login")
    public ResponseEntity<Map<String, Object>> studentLogin(@RequestBody StudentLogin b, HttpServletRequest req) {
        return respond(auth.studentLogin(b.prn(), b.password(), req.getRemoteAddr()), req);
    }

    @PostMapping("/login")
    public ResponseEntity<Map<String, Object>> staffLogin(@RequestBody StaffLogin b, HttpServletRequest req) {
        return respond(auth.staffLogin(b.username(), b.password(), req.getRemoteAddr()), req);
    }

    /** "Sign in with Google" for linked college accounts (students and staff). */
    @PostMapping("/google")
    public ResponseEntity<Map<String, Object>> google(@RequestBody GoogleCredential b, HttpServletRequest req) {
        return respond(auth.googleLogin(b.credential(), req.getRemoteAddr()), req);
    }

    @PostMapping("/email/send-code")
    public Map<String, Object> sendCode(@RequestBody SendCode b) {
        return auth.sendEmailCode(b.verificationToken(), b.email());
    }

    @PostMapping("/email/verify")
    public ResponseEntity<Map<String, Object>> verifyCode(@RequestBody VerifyCode b, HttpServletRequest req) {
        return respond(auth.verifyEmailCode(b.verificationToken(), b.email(), b.code()), req);
    }

    @PostMapping("/email/verify-google")
    public ResponseEntity<Map<String, Object>> verifyGoogle(@RequestBody GoogleVerify b, HttpServletRequest req) {
        return respond(auth.verifyEmailWithGoogle(b.verificationToken(), b.credential()), req);
    }

    @PostMapping("/mfa/verify")
    public ResponseEntity<Map<String, Object>> mfaVerify(@RequestBody MfaCode b, HttpServletRequest req) {
        return respond(auth.mfaVerify(b.mfaToken(), b.code(), b.recoveryCode(), req.getRemoteAddr()), req);
    }

    @PostMapping("/mfa/setup-confirm")
    public ResponseEntity<Map<String, Object>> mfaSetupConfirm(@RequestBody MfaCode b, HttpServletRequest req) {
        return respond(auth.mfaSetupConfirm(b.mfaToken(), b.code(), req.getRemoteAddr()), req);
    }

    // ------------------------------------------------------------------ session

    @GetMapping("/me")
    public Map<String, Object> me() {
        return auth.me(currentUser.user());
    }

    @PostMapping("/logout")
    public ResponseEntity<Map<String, Object>> logout() {
        var a = SecurityContextHolder.getContext().getAuthentication();
        if (a != null && a.getPrincipal() instanceof AuthUser u && u.sessionId() != null) {
            sessions.revokeBySid(u.sessionId(), "logout");
            audit.logAs(u.username(), "LOGOUT", "");
        }
        return ResponseEntity.ok().header(HttpHeaders.SET_COOKIE, sessions.clearCookie().toString()).body(Map.of("ok", true));
    }

    @GetMapping("/sessions")
    public List<Map<String, Object>> sessionList() {
        AuthUser p = currentUser.principal();
        List<Map<String, Object>> out = new ArrayList<>();
        for (UserSession s : sessions.active(p.userId())) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", s.getId());
            m.put("current", s.getSessionId().equals(p.sessionId()));
            m.put("method", s.getMethod());
            m.put("ip", s.getIp());
            m.put("userAgent", s.getUserAgent());
            m.put("createdAt", s.getCreatedAt());
            m.put("lastSeenAt", s.getLastSeenAt());
            out.add(m);
        }
        return out;
    }

    @DeleteMapping("/sessions/{id}")
    public Map<String, Object> revokeSession(@PathVariable Long id) {
        AuthUser p = currentUser.principal();
        if (!sessions.revoke(p.userId(), id, "revoked by user")) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        audit.log("SESSION_REVOKED", "#" + id);
        return Map.of("ok", true);
    }

    @PostMapping("/sessions/revoke-others")
    public Map<String, Object> revokeOthers() {
        AuthUser p = currentUser.principal();
        int n = sessions.revokeAll(p.userId(), p.sessionId(), "logged out from another device");
        audit.log("SESSIONS_REVOKED", n + " other sessions");
        return Map.of("revoked", n);
    }

    // ------------------------------------------------------------------ account security

    @GetMapping("/security")
    public Map<String, Object> security() {
        return auth.securityInfo(currentUser.user());
    }

    @PostMapping("/mfa/setup")
    public Map<String, Object> mfaSetupStart() {
        return auth.startMfaSetup(currentUser.user());
    }

    @PostMapping("/mfa/setup/confirm")
    public Map<String, Object> mfaSetupConfirmLoggedIn(@RequestBody Code b, HttpServletRequest req) {
        return auth.confirmMfaSetup(currentUser.user(), b.code(), req.getRemoteAddr());
    }

    @PostMapping("/mfa/recovery-codes")
    public Map<String, Object> recoveryCodes(@RequestBody Code b, HttpServletRequest req) {
        return auth.regenerateRecoveryCodes(currentUser.user(), b.code(), req.getRemoteAddr());
    }

    @PostMapping("/google/link")
    public Map<String, Object> linkGoogle(@RequestBody GoogleCredential b) {
        return auth.linkGoogle(currentUser.user(), b.credential());
    }

    @PostMapping("/change-password")
    public Map<String, Object> changePassword(@RequestBody ChangePassword b) {
        AuthUser p = currentUser.principal();
        User u = currentUser.user();
        auth.changePassword(u, b.currentPassword(), b.newPassword());
        int n = sessions.revokeAll(u.getId(), p.sessionId(), "password changed");
        return Map.of("ok", true, "otherSessionsEnded", n);
    }
}
