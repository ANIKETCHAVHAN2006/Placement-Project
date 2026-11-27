package com.pccoe.placement.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.persistence.*;

import java.time.LocalDateTime;

/** A job offer to a student. Created when the placement cell marks an application Selected; the student accepts or declines it. */
@JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
@Entity
@Table(name = "offers")
public class Offer {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "student_id")
    @JsonIgnoreProperties({"collegeEmail", "emailVerifiedAt"})
    private Student student;

    private Long applicationId;
    private Long opportunityId;
    private Long companyId;
    private String companyName;
    private String role;
    @Enumerated(EnumType.STRING) @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.VARCHAR)
    private Enums.JobType jobType;
    private Double packageLpa;
    private Integer stipendPerMonth;
    private String location;
    private LocalDateTime joiningDate;

    @Enumerated(EnumType.STRING) @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.VARCHAR)
    private Enums.OfferTier tier = Enums.OfferTier.REGULAR;
    @Enumerated(EnumType.STRING) @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.VARCHAR)
    private Enums.OfferStatus status = Enums.OfferStatus.PENDING;

    private LocalDateTime issuedAt = LocalDateTime.now();
    private LocalDateTime respondBy;
    private LocalDateTime respondedAt;
    /** STUDENT, or the staff username who recorded the answer for the student. */
    private String respondedBy;
    @Column(length = org.hibernate.Length.LONG)
    private String responseNote;
    private boolean reminderSent;

    /** Offer letter, AES-GCM encrypted on disk like other private documents. */
    @JsonIgnore
    private String letterStorageKey;
    private String letterFileName;
    private String letterContentType;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Student getStudent() { return student; }
    public void setStudent(Student student) { this.student = student; }
    public Long getApplicationId() { return applicationId; }
    public void setApplicationId(Long applicationId) { this.applicationId = applicationId; }
    public Long getOpportunityId() { return opportunityId; }
    public void setOpportunityId(Long opportunityId) { this.opportunityId = opportunityId; }
    public Long getCompanyId() { return companyId; }
    public void setCompanyId(Long companyId) { this.companyId = companyId; }
    public String getCompanyName() { return companyName; }
    public void setCompanyName(String companyName) { this.companyName = companyName; }
    public String getRole() { return role; }
    public void setRole(String role) { this.role = role; }
    public Enums.JobType getJobType() { return jobType; }
    public void setJobType(Enums.JobType jobType) { this.jobType = jobType; }
    public Double getPackageLpa() { return packageLpa; }
    public void setPackageLpa(Double packageLpa) { this.packageLpa = packageLpa; }
    public Integer getStipendPerMonth() { return stipendPerMonth; }
    public void setStipendPerMonth(Integer stipendPerMonth) { this.stipendPerMonth = stipendPerMonth; }
    public String getLocation() { return location; }
    public void setLocation(String location) { this.location = location; }
    public LocalDateTime getJoiningDate() { return joiningDate; }
    public void setJoiningDate(LocalDateTime joiningDate) { this.joiningDate = joiningDate; }
    public Enums.OfferTier getTier() { return tier; }
    public void setTier(Enums.OfferTier tier) { this.tier = tier; }
    public Enums.OfferStatus getStatus() { return status; }
    public void setStatus(Enums.OfferStatus status) { this.status = status; }
    public LocalDateTime getIssuedAt() { return issuedAt; }
    public void setIssuedAt(LocalDateTime issuedAt) { this.issuedAt = issuedAt; }
    public LocalDateTime getRespondBy() { return respondBy; }
    public void setRespondBy(LocalDateTime respondBy) { this.respondBy = respondBy; }
    public LocalDateTime getRespondedAt() { return respondedAt; }
    public void setRespondedAt(LocalDateTime respondedAt) { this.respondedAt = respondedAt; }
    public String getRespondedBy() { return respondedBy; }
    public void setRespondedBy(String respondedBy) { this.respondedBy = respondedBy; }
    public String getResponseNote() { return responseNote; }
    public void setResponseNote(String responseNote) { this.responseNote = responseNote; }
    public boolean isReminderSent() { return reminderSent; }
    public void setReminderSent(boolean reminderSent) { this.reminderSent = reminderSent; }
    public String getLetterStorageKey() { return letterStorageKey; }
    public void setLetterStorageKey(String letterStorageKey) { this.letterStorageKey = letterStorageKey; }
    public String getLetterFileName() { return letterFileName; }
    public void setLetterFileName(String letterFileName) { this.letterFileName = letterFileName; }
    public String getLetterContentType() { return letterContentType; }
    public void setLetterContentType(String letterContentType) { this.letterContentType = letterContentType; }
    public boolean isHasLetter() { return letterStorageKey != null; }
}
