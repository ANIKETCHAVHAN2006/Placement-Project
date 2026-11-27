package com.pccoe.placement.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.persistence.*;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * A placement / internship notice. Eligibility lists (colleges, departments, courses,
 * pass-out years) are stored as comma-separated values; an empty value means "any".
 */
@JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
@Entity
@Table(name = "opportunities")
public class Opportunity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "company_id")
    private Company company;

    // ---- Job / internship ----
    private String role;
    @Column(length = org.hibernate.Length.LONG)
    private String description;
    @Enumerated(EnumType.STRING) @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.VARCHAR)
    private Enums.JobType jobType = Enums.JobType.FULL_TIME;
    @Enumerated(EnumType.STRING) @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.VARCHAR)
    private Enums.InternshipSeason internshipSeason;
    @Enumerated(EnumType.STRING) @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.VARCHAR)
    private Enums.WorkMode workMode = Enums.WorkMode.ON_SITE;
    private Double packageLpa;        // full-time CTC in LPA (lower bound when a range is given)
    private Double packageMaxLpa;     // upper bound of a salary range, e.g. 3.5 - 5.5 LPA
    private Double ppoPackageLpa;     // package offered on PPO conversion (internships)
    private Integer stipendPerMonth;  // internship stipend in INR
    private String duration;          // e.g. "6 months"
    private Integer durationMonths;
    private boolean ppoAvailable;
    private String location;
    private Integer vacancies;

    // ---- Eligibility ----
    @Column(length = org.hibernate.Length.LONG)
    private String eligibleColleges;
    @Column(length = org.hibernate.Length.LONG)
    private String eligibleDepartments;
    private String eligibleCourses;
    private String eligiblePassoutYears;
    private String eligibleCurrentYears;
    private Double minCgpa;
    private Double minPercentage;
    private Integer maxBacklogs;
    private Boolean activeBacklogsAllowed = Boolean.FALSE;
    private Boolean diplomaAllowed = Boolean.TRUE;
    private String genderRestriction; // only if officially specified
    @Column(length = org.hibernate.Length.LONG)
    private String otherRequirements;
    /** "Only unplaced students can apply" - students already placed in a full-time role are not eligible. */
    private Boolean unplacedOnly = Boolean.FALSE;
    @Column(length = org.hibernate.Length.LONG)
    private String bondDetails;

    // ---- Schedule ----
    private LocalDateTime noticeDate;
    /** Day the company visits / conducts the drive. */
    private LocalDateTime driveDate;
    private LocalDateTime registrationStart;
    private LocalDateTime registrationDeadline;
    private LocalDateTime shortlistDate;
    private LocalDateTime aptitudeTestDate;
    private LocalDateTime technicalTestDate;
    private LocalDateTime groupDiscussionDate;
    private LocalDateTime technicalInterviewDate;
    private LocalDateTime hrInterviewDate;
    private LocalDateTime presentationDate;
    private LocalDateTime resultDate;
    private LocalDateTime joiningDate;

    // ---- Application ----
    private String applicationLink;
    /** Some drives need a second registration on the company's own portal. */
    private String companyRegistrationLink;
    private String contactPerson;
    private String contactEmail;
    @Column(length = org.hibernate.Length.LONG)
    private String instructions;

    // ---- Lifecycle ----
    @Enumerated(EnumType.STRING) @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.VARCHAR)
    private Enums.OpportunityStatus status = Enums.OpportunityStatus.DRAFT;
    private LocalDateTime publishAt;
    private LocalDateTime publishedAt;
    @Enumerated(EnumType.STRING) @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.VARCHAR)
    private Enums.OpportunitySource source = Enums.OpportunitySource.MANUAL;
    private Long importedNoticeId;
    private String academicYear; // e.g. "2026-27"

    /** Live drive-day status shown to registered students, e.g. "Round 2 in progress, Lab 3". */
    @Column(length = 300)
    private String liveStatus;
    private LocalDateTime liveStatusAt;

    /** Recruiter account that submitted this drive through the job notification form (JNF), if any. */
    private Long submittedByUserId;
    @Column(length = org.hibernate.Length.LONG)
    private String recruiterNote;

    /** Placement-policy tier. Empty = worked out from the package (Regular / Dream / Super Dream thresholds). */
    @Enumerated(EnumType.STRING) @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.VARCHAR)
    private Enums.OfferTier tierOverride;

    /** Extra questions on the in-app registration form. */
    @Convert(converter = JsonConverters.Questions.class)
    @Column(length = org.hibernate.Length.LONG)
    private List<RegistrationQuestion> registrationQuestions = new ArrayList<>();
    private LocalDateTime createdAt = LocalDateTime.now();
    private LocalDateTime updatedAt = LocalDateTime.now();

    public boolean isInternship() {
        return jobType == Enums.JobType.INTERNSHIP || jobType == Enums.JobType.INTERNSHIP_PPO;
    }

    public Double getPackageMaxLpa() { return packageMaxLpa; }
    public void setPackageMaxLpa(Double packageMaxLpa) { this.packageMaxLpa = packageMaxLpa; }
    public Double getPpoPackageLpa() { return ppoPackageLpa; }
    public void setPpoPackageLpa(Double ppoPackageLpa) { this.ppoPackageLpa = ppoPackageLpa; }
    public Boolean getUnplacedOnly() { return unplacedOnly; }
    public void setUnplacedOnly(Boolean unplacedOnly) { this.unplacedOnly = unplacedOnly; }
    public String getBondDetails() { return bondDetails; }
    public void setBondDetails(String bondDetails) { this.bondDetails = bondDetails; }
    public LocalDateTime getDriveDate() { return driveDate; }
    public void setDriveDate(LocalDateTime driveDate) { this.driveDate = driveDate; }
    public String getCompanyRegistrationLink() { return companyRegistrationLink; }
    public void setCompanyRegistrationLink(String companyRegistrationLink) { this.companyRegistrationLink = companyRegistrationLink; }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Company getCompany() { return company; }
    public void setCompany(Company company) { this.company = company; }
    public String getRole() { return role; }
    public void setRole(String role) { this.role = role; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public Enums.JobType getJobType() { return jobType; }
    public void setJobType(Enums.JobType jobType) { this.jobType = jobType; }
    public Enums.InternshipSeason getInternshipSeason() { return internshipSeason; }
    public void setInternshipSeason(Enums.InternshipSeason internshipSeason) { this.internshipSeason = internshipSeason; }
    public Enums.WorkMode getWorkMode() { return workMode; }
    public void setWorkMode(Enums.WorkMode workMode) { this.workMode = workMode; }
    public Double getPackageLpa() { return packageLpa; }
    public void setPackageLpa(Double packageLpa) { this.packageLpa = packageLpa; }
    public Integer getStipendPerMonth() { return stipendPerMonth; }
    public void setStipendPerMonth(Integer stipendPerMonth) { this.stipendPerMonth = stipendPerMonth; }
    public String getDuration() { return duration; }
    public void setDuration(String duration) { this.duration = duration; }
    public Integer getDurationMonths() { return durationMonths; }
    public void setDurationMonths(Integer durationMonths) { this.durationMonths = durationMonths; }
    public boolean isPpoAvailable() { return ppoAvailable; }
    public void setPpoAvailable(boolean ppoAvailable) { this.ppoAvailable = ppoAvailable; }
    public String getLocation() { return location; }
    public void setLocation(String location) { this.location = location; }
    public Integer getVacancies() { return vacancies; }
    public void setVacancies(Integer vacancies) { this.vacancies = vacancies; }
    public String getEligibleColleges() { return eligibleColleges; }
    public void setEligibleColleges(String eligibleColleges) { this.eligibleColleges = eligibleColleges; }
    public String getEligibleDepartments() { return eligibleDepartments; }
    public void setEligibleDepartments(String eligibleDepartments) { this.eligibleDepartments = eligibleDepartments; }
    public String getEligibleCourses() { return eligibleCourses; }
    public void setEligibleCourses(String eligibleCourses) { this.eligibleCourses = eligibleCourses; }
    public String getEligiblePassoutYears() { return eligiblePassoutYears; }
    public void setEligiblePassoutYears(String eligiblePassoutYears) { this.eligiblePassoutYears = eligiblePassoutYears; }
    public String getEligibleCurrentYears() { return eligibleCurrentYears; }
    public void setEligibleCurrentYears(String eligibleCurrentYears) { this.eligibleCurrentYears = eligibleCurrentYears; }
    public Double getMinCgpa() { return minCgpa; }
    public void setMinCgpa(Double minCgpa) { this.minCgpa = minCgpa; }
    public Double getMinPercentage() { return minPercentage; }
    public void setMinPercentage(Double minPercentage) { this.minPercentage = minPercentage; }
    public Integer getMaxBacklogs() { return maxBacklogs; }
    public void setMaxBacklogs(Integer maxBacklogs) { this.maxBacklogs = maxBacklogs; }
    public Boolean getActiveBacklogsAllowed() { return activeBacklogsAllowed; }
    public void setActiveBacklogsAllowed(Boolean activeBacklogsAllowed) { this.activeBacklogsAllowed = activeBacklogsAllowed; }
    public Boolean getDiplomaAllowed() { return diplomaAllowed; }
    public void setDiplomaAllowed(Boolean diplomaAllowed) { this.diplomaAllowed = diplomaAllowed; }
    public String getGenderRestriction() { return genderRestriction; }
    public void setGenderRestriction(String genderRestriction) { this.genderRestriction = genderRestriction; }
    public String getOtherRequirements() { return otherRequirements; }
    public void setOtherRequirements(String otherRequirements) { this.otherRequirements = otherRequirements; }
    public LocalDateTime getNoticeDate() { return noticeDate; }
    public void setNoticeDate(LocalDateTime noticeDate) { this.noticeDate = noticeDate; }
    public LocalDateTime getRegistrationStart() { return registrationStart; }
    public void setRegistrationStart(LocalDateTime registrationStart) { this.registrationStart = registrationStart; }
    public LocalDateTime getRegistrationDeadline() { return registrationDeadline; }
    public void setRegistrationDeadline(LocalDateTime registrationDeadline) { this.registrationDeadline = registrationDeadline; }
    public LocalDateTime getShortlistDate() { return shortlistDate; }
    public void setShortlistDate(LocalDateTime shortlistDate) { this.shortlistDate = shortlistDate; }
    public LocalDateTime getAptitudeTestDate() { return aptitudeTestDate; }
    public void setAptitudeTestDate(LocalDateTime aptitudeTestDate) { this.aptitudeTestDate = aptitudeTestDate; }
    public LocalDateTime getTechnicalTestDate() { return technicalTestDate; }
    public void setTechnicalTestDate(LocalDateTime technicalTestDate) { this.technicalTestDate = technicalTestDate; }
    public LocalDateTime getGroupDiscussionDate() { return groupDiscussionDate; }
    public void setGroupDiscussionDate(LocalDateTime groupDiscussionDate) { this.groupDiscussionDate = groupDiscussionDate; }
    public LocalDateTime getTechnicalInterviewDate() { return technicalInterviewDate; }
    public void setTechnicalInterviewDate(LocalDateTime technicalInterviewDate) { this.technicalInterviewDate = technicalInterviewDate; }
    public LocalDateTime getHrInterviewDate() { return hrInterviewDate; }
    public void setHrInterviewDate(LocalDateTime hrInterviewDate) { this.hrInterviewDate = hrInterviewDate; }
    public LocalDateTime getPresentationDate() { return presentationDate; }
    public void setPresentationDate(LocalDateTime presentationDate) { this.presentationDate = presentationDate; }
    public LocalDateTime getResultDate() { return resultDate; }
    public void setResultDate(LocalDateTime resultDate) { this.resultDate = resultDate; }
    public LocalDateTime getJoiningDate() { return joiningDate; }
    public void setJoiningDate(LocalDateTime joiningDate) { this.joiningDate = joiningDate; }
    public String getApplicationLink() { return applicationLink; }
    public void setApplicationLink(String applicationLink) { this.applicationLink = applicationLink; }
    public String getContactPerson() { return contactPerson; }
    public void setContactPerson(String contactPerson) { this.contactPerson = contactPerson; }
    public String getContactEmail() { return contactEmail; }
    public void setContactEmail(String contactEmail) { this.contactEmail = contactEmail; }
    public String getInstructions() { return instructions; }
    public void setInstructions(String instructions) { this.instructions = instructions; }
    public Enums.OpportunityStatus getStatus() { return status; }
    public void setStatus(Enums.OpportunityStatus status) { this.status = status; }
    public LocalDateTime getPublishAt() { return publishAt; }
    public void setPublishAt(LocalDateTime publishAt) { this.publishAt = publishAt; }
    public LocalDateTime getPublishedAt() { return publishedAt; }
    public void setPublishedAt(LocalDateTime publishedAt) { this.publishedAt = publishedAt; }
    public Enums.OpportunitySource getSource() { return source; }
    public void setSource(Enums.OpportunitySource source) { this.source = source; }
    public Long getImportedNoticeId() { return importedNoticeId; }
    public void setImportedNoticeId(Long importedNoticeId) { this.importedNoticeId = importedNoticeId; }
    public String getAcademicYear() { return academicYear; }
    public void setAcademicYear(String academicYear) { this.academicYear = academicYear; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
    public List<RegistrationQuestion> getRegistrationQuestions() { return registrationQuestions == null ? new ArrayList<>() : registrationQuestions; }
    public void setRegistrationQuestions(List<RegistrationQuestion> registrationQuestions) { this.registrationQuestions = registrationQuestions; }
    public Enums.OfferTier getTierOverride() { return tierOverride; }
    public void setTierOverride(Enums.OfferTier tierOverride) { this.tierOverride = tierOverride; }
    public Long getSubmittedByUserId() { return submittedByUserId; }
    public void setSubmittedByUserId(Long submittedByUserId) { this.submittedByUserId = submittedByUserId; }
    public String getRecruiterNote() { return recruiterNote; }
    public void setRecruiterNote(String recruiterNote) { this.recruiterNote = recruiterNote; }
    public String getLiveStatus() { return liveStatus; }
    public void setLiveStatus(String liveStatus) { this.liveStatus = liveStatus; }
    public LocalDateTime getLiveStatusAt() { return liveStatusAt; }
    public void setLiveStatusAt(LocalDateTime liveStatusAt) { this.liveStatusAt = liveStatusAt; }
}
