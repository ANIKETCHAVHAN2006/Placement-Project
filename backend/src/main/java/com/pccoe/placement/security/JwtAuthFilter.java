package com.pccoe.placement.security;

import com.pccoe.placement.model.UserSession;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Authenticates a request from the httpOnly session cookie (browser) or an Authorization: Bearer header (API
 * clients). The token must name an active server-side session. For cookie logins, state-changing requests must
 * carry the X-Requested-With: PlaceHub header, which other websites cannot add (CSRF protection on top of SameSite).
 */
@Component
public class JwtAuthFilter extends OncePerRequestFilter {
    public static final String CSRF_HEADER = "X-Requested-With";
    public static final String CSRF_VALUE = "PlaceHub";
    private static final Set<String> SAFE = Set.of("GET", "HEAD", "OPTIONS");

    private final JwtService jwtService;
    private final SessionService sessions;

    public JwtAuthFilter(JwtService jwtService, SessionService sessions) {
        this.jwtService = jwtService;
        this.sessions = sessions;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String header = request.getHeader("Authorization");
        String token = null;
        boolean fromCookie = false;
        if (header != null && header.startsWith("Bearer ")) {
            token = header.substring(7);
        } else if (request.getCookies() != null) {
            for (Cookie c : request.getCookies()) {
                if (SessionService.COOKIE.equals(c.getName()) && !c.getValue().isBlank()) { token = c.getValue(); fromCookie = true; }
            }
        }
        if (fromCookie && !SAFE.contains(request.getMethod()) && !CSRF_VALUE.equals(request.getHeader(CSRF_HEADER))) {
            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
            response.setContentType("application/json");
            response.getWriter().write("{\"error\":\"Request blocked (missing security header). Reload the page.\"}");
            return;
        }
        if (token != null) {
            try {
                Claims claims = jwtService.parse(token);
                String sid = claims.get("sid", String.class);
                if (claims.get("purpose") == null && sid != null) { // step tokens (e.g. email-verify) are never logins
                    Optional<UserSession> s = sessions.validate(sid);
                    if (s.isPresent() && s.get().getUserId().equals(Long.valueOf(claims.getSubject()))) {
                        String role = claims.get("role", String.class);
                        AuthUser user = new AuthUser(Long.valueOf(claims.getSubject()), claims.get("username", String.class), role, sid);
                        var auth = new UsernamePasswordAuthenticationToken(user, null, List.of(new SimpleGrantedAuthority("ROLE_" + role)));
                        SecurityContextHolder.getContext().setAuthentication(auth);
                    }
                }
            } catch (JwtException | IllegalArgumentException e) {
                SecurityContextHolder.clearContext();
            }
        }
        chain.doFilter(request, response);
    }
}
