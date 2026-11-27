package com.pccoe.placement.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.persistence.*;

import java.time.LocalDateTime;

/** Login account. Students authenticate via ERP; admins/coordinators via local password. */
@JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
@Entity
@Table(name = "users")
public class User {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(unique = true, nullable = false)
    private String username;

    @JsonIgnore
    private String passwordHash;

    @Enumerated(EnumType.STRING) @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.VARCHAR)
    private Enums.Role role;

    private String displayName;

    /** For coordinators: the department they coordinate. */
    private String department;

    @OneToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "student_id")
    private Student student;

    private boolean active = true;
    /** For staff: the college this account manages (e.g. "PCCOE&R"). Empty = whole PCET group. */
    private String college;
    private LocalDateTime lastLoginAt;

    /** Staff: the college Google account linked for "Sign in with Google". */
    @Column(unique = true)
    private String email;
    @JsonIgnore
    @Column(unique = true)
    private String googleSub;

    // ---- two-step login (TOTP authenticator app); secrets are AES-encrypted
    @JsonIgnore
    private String totpSecret;
    @JsonIgnore
    private String totpPendingSecret;
    private boolean totpEnabled;
    @JsonIgnore
    private long totpLastStep;
    /** BCrypt hashes of unused one-time backup codes, newline separated. */
    @JsonIgnore
    @Column(length = org.hibernate.Length.LONG)
    private String recoveryCodes;
    private LocalDateTime mfaEnabledAt;

    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getGoogleSub() { return googleSub; }
    public void setGoogleSub(String googleSub) { this.googleSub = googleSub; }
    public String getTotpSecret() { return totpSecret; }
    public void setTotpSecret(String totpSecret) { this.totpSecret = totpSecret; }
    public String getTotpPendingSecret() { return totpPendingSecret; }
    public void setTotpPendingSecret(String totpPendingSecret) { this.totpPendingSecret = totpPendingSecret; }
    public boolean isTotpEnabled() { return totpEnabled; }
    public void setTotpEnabled(boolean totpEnabled) { this.totpEnabled = totpEnabled; }
    public long getTotpLastStep() { return totpLastStep; }
    public void setTotpLastStep(long totpLastStep) { this.totpLastStep = totpLastStep; }
    public String getRecoveryCodes() { return recoveryCodes; }
    public void setRecoveryCodes(String recoveryCodes) { this.recoveryCodes = recoveryCodes; }
    public LocalDateTime getMfaEnabledAt() { return mfaEnabledAt; }
    public void setMfaEnabledAt(LocalDateTime mfaEnabledAt) { this.mfaEnabledAt = mfaEnabledAt; }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }
    public String getPasswordHash() { return passwordHash; }
    public void setPasswordHash(String passwordHash) { this.passwordHash = passwordHash; }
    public Enums.Role getRole() { return role; }
    public void setRole(Enums.Role role) { this.role = role; }
    public String getDisplayName() { return displayName; }
    public void setDisplayName(String displayName) { this.displayName = displayName; }
    public String getDepartment() { return department; }
    public void setDepartment(String department) { this.department = department; }
    public Student getStudent() { return student; }
    public void setStudent(Student student) { this.student = student; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
    public LocalDateTime getLastLoginAt() { return lastLoginAt; }
    public void setLastLoginAt(LocalDateTime lastLoginAt) { this.lastLoginAt = lastLoginAt; }
    public String getCollege() { return college; }
    public void setCollege(String college) { this.college = college; }
}
