package com.pccoe.placement.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.persistence.*;

import java.time.LocalDateTime;

/** Student profile, synced from the college ERP on every login. */
@JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
@Entity
@Table(name = "students")
public class Student {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** PRN / ERP ID */
    @Column(unique = true, nullable = false)
    private String prn;

    private String name;
    private String email;
    private String mobile;
    private String college;
    private String department;
    private String course;       // e.g. B.E., B.Tech, M.E., MCA
    private Integer currentYear; // 1-4
    private Integer passoutYear;
    private String batch;        // e.g. "2023-2027"
    private Double cgpa;
    private Double percentage;
    private Integer totalBacklogs = 0;
    private Integer activeBacklogs = 0;
    private boolean diplomaHolder = false;
    private String gender;
    private String photoUrl;

    @Enumerated(EnumType.STRING) @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.VARCHAR)
    private Enums.PlacementStatus placementStatus = Enums.PlacementStatus.NOT_PLACED;

    private LocalDateTime erpSyncedAt;

    /** Verified college email (e.g. name@pccoepune.org). Set only after the student enters the emailed code. */
    @Column(unique = true)
    private String collegeEmail;

    /** The student agreed to appear (name, branch, company) on the public placed-students page. */
    private boolean publicGalleryConsent;
    /** DPDP Act: which privacy notice version the student accepted, and when. */
    private String consentVersion;
    private LocalDateTime consentAt;
    private LocalDateTime emailVerifiedAt;
    /** Portal language chosen by the student: en, mr (Marathi) or hi (Hindi). Empty = English. */
    @Column(length = 5)
    private String language;
    public String getLanguage() { return language; }
    public void setLanguage(String language) { this.language = language; }

    /** Set when the row came from an Excel import (Data import page), so that import can be undone. */
    @com.fasterxml.jackson.annotation.JsonIgnore
    private Long importBatchId;
    public Long getImportBatchId() { return importBatchId; }
    public void setImportBatchId(Long importBatchId) { this.importBatchId = importBatchId; }

    public String getCollegeEmail() { return collegeEmail; }
    public void setCollegeEmail(String collegeEmail) { this.collegeEmail = collegeEmail; }
    public LocalDateTime getEmailVerifiedAt() { return emailVerifiedAt; }
    public void setEmailVerifiedAt(LocalDateTime emailVerifiedAt) { this.emailVerifiedAt = emailVerifiedAt; }
    public boolean isEmailVerified() { return collegeEmail != null && emailVerifiedAt != null; }
    /** Where notifications go: the verified college email if there is one, otherwise the ERP email. */
    public String notificationEmail() { return isEmailVerified() ? collegeEmail : email; }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getPrn() { return prn; }
    public void setPrn(String prn) { this.prn = prn; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getMobile() { return mobile; }
    public void setMobile(String mobile) { this.mobile = mobile; }
    public String getCollege() { return college; }
    public void setCollege(String college) { this.college = college; }
    public String getDepartment() { return department; }
    public void setDepartment(String department) { this.department = department; }
    public String getCourse() { return course; }
    public void setCourse(String course) { this.course = course; }
    public Integer getCurrentYear() { return currentYear; }
    public void setCurrentYear(Integer currentYear) { this.currentYear = currentYear; }
    public Integer getPassoutYear() { return passoutYear; }
    public void setPassoutYear(Integer passoutYear) { this.passoutYear = passoutYear; }
    public String getBatch() { return batch; }
    public void setBatch(String batch) { this.batch = batch; }
    public Double getCgpa() { return cgpa; }
    public void setCgpa(Double cgpa) { this.cgpa = cgpa; }
    public Double getPercentage() { return percentage; }
    public void setPercentage(Double percentage) { this.percentage = percentage; }
    public Integer getTotalBacklogs() { return totalBacklogs; }
    public void setTotalBacklogs(Integer totalBacklogs) { this.totalBacklogs = totalBacklogs; }
    public Integer getActiveBacklogs() { return activeBacklogs; }
    public void setActiveBacklogs(Integer activeBacklogs) { this.activeBacklogs = activeBacklogs; }
    public boolean isDiplomaHolder() { return diplomaHolder; }
    public void setDiplomaHolder(boolean diplomaHolder) { this.diplomaHolder = diplomaHolder; }
    public String getGender() { return gender; }
    public void setGender(String gender) { this.gender = gender; }
    public String getPhotoUrl() { return photoUrl; }
    public void setPhotoUrl(String photoUrl) { this.photoUrl = photoUrl; }
    public Enums.PlacementStatus getPlacementStatus() { return placementStatus; }
    public void setPlacementStatus(Enums.PlacementStatus placementStatus) { this.placementStatus = placementStatus; }
    public LocalDateTime getErpSyncedAt() { return erpSyncedAt; }
    public void setErpSyncedAt(LocalDateTime erpSyncedAt) { this.erpSyncedAt = erpSyncedAt; }
    public boolean isPublicGalleryConsent() { return publicGalleryConsent; }
    public void setPublicGalleryConsent(boolean publicGalleryConsent) { this.publicGalleryConsent = publicGalleryConsent; }
    public String getConsentVersion() { return consentVersion; }
    public void setConsentVersion(String consentVersion) { this.consentVersion = consentVersion; }
    public LocalDateTime getConsentAt() { return consentAt; }
    public void setConsentAt(LocalDateTime consentAt) { this.consentAt = consentAt; }
}
