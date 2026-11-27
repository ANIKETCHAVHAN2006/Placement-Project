package com.pccoe.placement.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.persistence.*;

import java.time.LocalDateTime;

/** A company HR contact's account details and approval state. The login itself is a User with role RECRUITER. */
@JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
@Entity
@Table(name = "recruiter_profiles")
public class RecruiterProfile {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(unique = true, nullable = false)
    private Long userId;
    private String email;
    private String contactName;
    private String designation;
    private String phone;
    /** What the recruiter typed; the placement cell links the account to a Company on approval. */
    private String companyName;
    private String website;
    private Long companyId;
    @Enumerated(EnumType.STRING) @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.VARCHAR)
    private Enums.RecruiterStatus status = Enums.RecruiterStatus.PENDING_EMAIL;
    @JsonIgnore
    private String codeHash;
    @JsonIgnore
    private LocalDateTime codeExpiresAt;
    @JsonIgnore
    private LocalDateTime codeSentAt;
    @JsonIgnore
    private int codeAttempts;
    private LocalDateTime emailVerifiedAt;
    private LocalDateTime createdAt = LocalDateTime.now();
    private String reviewedBy;
    private LocalDateTime reviewedAt;
    @Column(length = org.hibernate.Length.LONG)
    private String reviewNote;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getUserId() { return userId; }
    public void setUserId(Long userId) { this.userId = userId; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getContactName() { return contactName; }
    public void setContactName(String contactName) { this.contactName = contactName; }
    public String getDesignation() { return designation; }
    public void setDesignation(String designation) { this.designation = designation; }
    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }
    public String getCompanyName() { return companyName; }
    public void setCompanyName(String companyName) { this.companyName = companyName; }
    public String getWebsite() { return website; }
    public void setWebsite(String website) { this.website = website; }
    public Long getCompanyId() { return companyId; }
    public void setCompanyId(Long companyId) { this.companyId = companyId; }
    public Enums.RecruiterStatus getStatus() { return status; }
    public void setStatus(Enums.RecruiterStatus status) { this.status = status; }
    public String getCodeHash() { return codeHash; }
    public void setCodeHash(String codeHash) { this.codeHash = codeHash; }
    public LocalDateTime getCodeExpiresAt() { return codeExpiresAt; }
    public void setCodeExpiresAt(LocalDateTime codeExpiresAt) { this.codeExpiresAt = codeExpiresAt; }
    public LocalDateTime getCodeSentAt() { return codeSentAt; }
    public void setCodeSentAt(LocalDateTime codeSentAt) { this.codeSentAt = codeSentAt; }
    public int getCodeAttempts() { return codeAttempts; }
    public void setCodeAttempts(int codeAttempts) { this.codeAttempts = codeAttempts; }
    public LocalDateTime getEmailVerifiedAt() { return emailVerifiedAt; }
    public void setEmailVerifiedAt(LocalDateTime emailVerifiedAt) { this.emailVerifiedAt = emailVerifiedAt; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    public String getReviewedBy() { return reviewedBy; }
    public void setReviewedBy(String reviewedBy) { this.reviewedBy = reviewedBy; }
    public LocalDateTime getReviewedAt() { return reviewedAt; }
    public void setReviewedAt(LocalDateTime reviewedAt) { this.reviewedAt = reviewedAt; }
    public String getReviewNote() { return reviewNote; }
    public void setReviewNote(String reviewNote) { this.reviewNote = reviewNote; }

    /** The email domain differs from the website's domain (shown to the placement cell as a warning). */
    public boolean isDomainMismatch() {
        if (email == null || website == null || website.isBlank()) return false;
        String d = email.substring(email.indexOf('@') + 1).toLowerCase();
        String w = website.toLowerCase().replaceFirst("^https?://", "").replaceFirst("^www\\.", "").replaceFirst("[/:?#].*$", "");
        return !(d.equals(w) || d.endsWith("." + w) || w.endsWith("." + d));
    }
}
