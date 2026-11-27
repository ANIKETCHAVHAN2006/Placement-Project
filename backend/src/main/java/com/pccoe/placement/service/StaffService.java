package com.pccoe.placement.service;

import com.pccoe.placement.model.Enums;
import com.pccoe.placement.model.User;
import com.pccoe.placement.repo.UserRepository;
import com.pccoe.placement.security.SessionService;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.*;

/** Placement-cell staff accounts (admins and coordinators), each optionally limited to one college. */
@Service
public class StaffService {
    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final SessionService sessions;
    private final AuditService audit;

    public StaffService(UserRepository users, PasswordEncoder encoder, SessionService sessions, AuditService audit) {
        this.users = users;
        this.encoder = encoder;
        this.sessions = sessions;
        this.audit = audit;
    }

    public List<Map<String, Object>> list() {
        List<Map<String, Object>> out = new ArrayList<>();
        for (User u : users.findAll()) {
            if (u.getRole() != Enums.Role.ADMIN && u.getRole() != Enums.Role.COORDINATOR) continue;
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", u.getId());
            m.put("username", u.getUsername());
            m.put("displayName", u.getDisplayName());
            m.put("email", u.getEmail());
            m.put("role", u.getRole());
            m.put("department", u.getDepartment());
            m.put("college", u.getCollege());
            m.put("active", u.isActive());
            m.put("mfaEnabled", u.isTotpEnabled());
            m.put("lastLoginAt", u.getLastLoginAt());
            out.add(m);
        }
        out.sort(Comparator.comparing((Map<String, Object> m) -> String.valueOf(m.get("role"))).thenComparing(m -> String.valueOf(m.get("username"))));
        return out;
    }

    public record NewStaff(String username, String displayName, String email, Enums.Role role, String department, String college, String password) {}

    @Transactional
    public Map<String, Object> create(NewStaff n, String by) {
        if (n.role() != Enums.Role.ADMIN && n.role() != Enums.Role.COORDINATOR) throw bad("Role must be admin or coordinator");
        String username = n.username() == null ? "" : n.username().trim().toLowerCase(Locale.ROOT);
        if (!username.matches("[a-z0-9._-]{3,40}")) throw bad("Username: 3-40 letters, digits, dot, dash or underscore");
        if (users.findByUsernameIgnoreCase(username).isPresent()) throw new ResponseStatusException(HttpStatus.CONFLICT, "That username is taken");
        if (n.role() == Enums.Role.COORDINATOR && (n.department() == null || n.department().isBlank())) throw bad("Coordinators need a department");
        String pw = n.password() == null ? "" : n.password();
        if (pw.length() < 10 || !pw.matches(".*[A-Za-z].*") || !pw.matches(".*\\d.*")) throw bad("Temporary password: 10+ characters with letters and numbers");
        if (n.email() != null && !n.email().isBlank() && users.findByEmailIgnoreCase(n.email().trim()).isPresent()) throw new ResponseStatusException(HttpStatus.CONFLICT, "That email is used by another account");
        User u = new User();
        u.setUsername(username);
        u.setDisplayName(n.displayName() == null || n.displayName().isBlank() ? username : n.displayName().trim());
        u.setEmail(n.email() == null || n.email().isBlank() ? null : n.email().trim().toLowerCase(Locale.ROOT));
        u.setRole(n.role());
        u.setDepartment(n.role() == Enums.Role.COORDINATOR ? n.department().trim() : null);
        u.setCollege(n.college() == null || n.college().isBlank() ? null : n.college().trim());
        u.setPasswordHash(encoder.encode(pw));
        u.setActive(true);
        users.save(u);
        audit.logAs(by, "STAFF_CREATED", username + " (" + n.role() + (u.getCollege() == null ? ", all colleges" : ", " + u.getCollege()) + ")");
        return Map.of("id", u.getId(), "username", username);
    }

    /** Lost phone: clears the authenticator so the next login sets it up again, and ends their sessions. */
    @Transactional
    public void resetMfa(Long id, String by) {
        User u = staff(id);
        u.setTotpEnabled(false);
        u.setTotpSecret(null);
        u.setTotpPendingSecret(null);
        u.setRecoveryCodes(null);
        u.setMfaEnabledAt(null);
        users.save(u);
        sessions.revokeAll(u.getId(), null, "two-step login reset by " + by);
        audit.logAs(by, "STAFF_MFA_RESET", u.getUsername());
    }

    @Transactional
    public void setActive(Long id, boolean active, String by, Long selfId) {
        User u = staff(id);
        if (u.getId().equals(selfId) && !active) throw bad("You can't disable your own account");
        u.setActive(active);
        users.save(u);
        if (!active) sessions.revokeAll(u.getId(), null, "account disabled by " + by);
        audit.logAs(by, active ? "STAFF_ENABLED" : "STAFF_DISABLED", u.getUsername());
    }

    private User staff(Long id) {
        return users.findById(id).filter(u -> u.getRole() == Enums.Role.ADMIN || u.getRole() == Enums.Role.COORDINATOR)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    private static ResponseStatusException bad(String m) { return new ResponseStatusException(HttpStatus.BAD_REQUEST, m); }
}
