package com.pccoe.placement.security;

import com.pccoe.placement.model.User;
import com.pccoe.placement.model.UserSession;
import com.pccoe.placement.repo.UserSessionRepository;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.List;
import java.util.Optional;

/**
 * Server-side login sessions. The browser holds an httpOnly, SameSite=Strict cookie whose signed token names a
 * session row; every request checks the row is still active, so logging out (or "log out other devices") takes
 * effect immediately. Sessions end after an idle period (shorter for staff) and an absolute maximum.
 */
@Service
public class SessionService {
    public static final String COOKIE = "PH_SESSION";
    private static final SecureRandom RANDOM = new SecureRandom();

    private final UserSessionRepository repo;
    private final JwtService jwt;
    private final long maxMinutes;
    private final long staffIdleMinutes;
    private final long studentIdleMinutes;
    private final boolean secureCookie;

    public SessionService(UserSessionRepository repo, JwtService jwt,
                          @Value("${app.jwt.expiry-minutes}") long maxMinutes,
                          @Value("${app.auth.idle-minutes.staff:30}") long staffIdleMinutes,
                          @Value("${app.auth.idle-minutes.student:120}") long studentIdleMinutes,
                          @Value("${app.auth.cookie-secure:true}") boolean secureCookie) {
        this.repo = repo;
        this.jwt = jwt;
        this.maxMinutes = maxMinutes;
        this.staffIdleMinutes = staffIdleMinutes;
        this.studentIdleMinutes = studentIdleMinutes;
        this.secureCookie = secureCookie;
    }

    public record Started(String token, ResponseCookie cookie) {}

    @Transactional
    public Started start(User u, String method, HttpServletRequest req) {
        byte[] b = new byte[24];
        RANDOM.nextBytes(b);
        String sid = Base64.getUrlEncoder().withoutPadding().encodeToString(b);
        UserSession s = new UserSession();
        s.setSessionId(sid);
        s.setUserId(u.getId());
        s.setRole(u.getRole().name());
        s.setMethod(method);
        if (req != null) {
            s.setIp(req.getRemoteAddr());
            String ua = req.getHeader("User-Agent");
            s.setUserAgent(ua == null ? null : ua.substring(0, Math.min(ua.length(), 300)));
        }
        s.setExpiresAt(LocalDateTime.now().plusMinutes(maxMinutes));
        repo.save(s);
        String token = jwt.issueSession(u.getId(), u.getUsername(), u.getRole().name(), maxMinutes, sid);
        return new Started(token, cookie(token, Duration.ofMinutes(maxMinutes)));
    }

    public ResponseCookie cookie(String value, Duration maxAge) {
        return ResponseCookie.from(COOKIE, value).httpOnly(true).secure(secureCookie).sameSite("Strict")
                .path("/api").maxAge(maxAge).build();
    }

    public ResponseCookie clearCookie() {
        return cookie("", Duration.ZERO);
    }

    private long idleMinutes(String role) {
        return "STUDENT".equals(role) ? studentIdleMinutes : staffIdleMinutes;
    }

    /** Active session for this id, refreshing its last-seen time (at most once a minute). */
    @Transactional
    public Optional<UserSession> validate(String sid) {
        if (sid == null) return Optional.empty();
        Optional<UserSession> o = repo.findBySessionId(sid);
        if (o.isEmpty()) return Optional.empty();
        UserSession s = o.get();
        LocalDateTime now = LocalDateTime.now();
        if (s.isRevoked()) return Optional.empty();
        if (s.getExpiresAt().isBefore(now)) { end(s, "expired"); return Optional.empty(); }
        if (s.getLastSeenAt().plusMinutes(idleMinutes(s.getRole())).isBefore(now)) { end(s, "idle"); return Optional.empty(); }
        if (s.getLastSeenAt().isBefore(now.minusSeconds(60))) {
            s.setLastSeenAt(now);
            repo.save(s);
        }
        return Optional.of(s);
    }

    private void end(UserSession s, String reason) {
        s.setRevoked(true);
        s.setRevokedReason(reason);
        repo.save(s);
    }

    public List<UserSession> active(Long userId) {
        LocalDateTime now = LocalDateTime.now();
        return repo.findByUserIdAndRevokedFalseOrderByLastSeenAtDesc(userId).stream()
                .filter(s -> s.getExpiresAt().isAfter(now) && s.getLastSeenAt().plusMinutes(idleMinutes(s.getRole())).isAfter(now))
                .toList();
    }

    @Transactional
    public boolean revoke(Long userId, Long id, String reason) {
        return repo.findById(id).filter(s -> s.getUserId().equals(userId) && !s.isRevoked())
                .map(s -> { end(s, reason); return true; }).orElse(false);
    }

    @Transactional
    public void revokeBySid(String sid, String reason) {
        repo.findBySessionId(sid).filter(s -> !s.isRevoked()).ifPresent(s -> end(s, reason));
    }

    /** Ends every session of the user except keepSid (null = all). Returns how many were ended. */
    @Transactional
    public int revokeAll(Long userId, String keepSid, String reason) {
        int n = 0;
        for (UserSession s : repo.findByUserIdAndRevokedFalseOrderByLastSeenAtDesc(userId)) {
            if (keepSid != null && keepSid.equals(s.getSessionId())) continue;
            end(s, reason);
            n++;
        }
        return n;
    }
}
