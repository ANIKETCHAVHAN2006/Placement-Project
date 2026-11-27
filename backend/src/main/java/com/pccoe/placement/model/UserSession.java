package com.pccoe.placement.model;

import jakarta.persistence.*;

import java.time.LocalDateTime;

/** A signed-in device. The login cookie carries only its id; revoking the row logs that device out at once. */
@Entity
@Table(name = "user_sessions", indexes = {@Index(columnList = "sessionId", unique = true), @Index(columnList = "userId")})
public class UserSession {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, length = 64)
    private String sessionId;
    private Long userId;
    private String role;
    /** PASSWORD, PASSWORD+TOTP, ERP, ERP+EMAIL_CODE, GOOGLE, ... */
    private String method;
    private String ip;
    @Column(length = 300)
    private String userAgent;
    private LocalDateTime createdAt = LocalDateTime.now();
    private LocalDateTime lastSeenAt = LocalDateTime.now();
    private LocalDateTime expiresAt;
    private boolean revoked;
    private String revokedReason;

    public Long getId() { return id; }
    public String getSessionId() { return sessionId; }
    public void setSessionId(String sessionId) { this.sessionId = sessionId; }
    public Long getUserId() { return userId; }
    public void setUserId(Long userId) { this.userId = userId; }
    public String getRole() { return role; }
    public void setRole(String role) { this.role = role; }
    public String getMethod() { return method; }
    public void setMethod(String method) { this.method = method; }
    public String getIp() { return ip; }
    public void setIp(String ip) { this.ip = ip; }
    public String getUserAgent() { return userAgent; }
    public void setUserAgent(String userAgent) { this.userAgent = userAgent; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getLastSeenAt() { return lastSeenAt; }
    public void setLastSeenAt(LocalDateTime lastSeenAt) { this.lastSeenAt = lastSeenAt; }
    public LocalDateTime getExpiresAt() { return expiresAt; }
    public void setExpiresAt(LocalDateTime expiresAt) { this.expiresAt = expiresAt; }
    public boolean isRevoked() { return revoked; }
    public void setRevoked(boolean revoked) { this.revoked = revoked; }
    public String getRevokedReason() { return revokedReason; }
    public void setRevokedReason(String revokedReason) { this.revokedReason = revokedReason; }
}
