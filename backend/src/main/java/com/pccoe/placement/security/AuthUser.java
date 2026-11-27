package com.pccoe.placement.security;

/** The principal stored in the SecurityContext for an authenticated request. */
public record AuthUser(Long userId, String username, String role, String sessionId) {
    public boolean isAdmin() { return "ADMIN".equals(role); }
    public boolean isCoordinator() { return "COORDINATOR".equals(role); }
    public boolean isStudent() { return "STUDENT".equals(role); }
}
