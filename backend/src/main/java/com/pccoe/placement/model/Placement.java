package com.pccoe.placement.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.persistence.*;

import java.time.LocalDateTime;

/** A confirmed offer. Denormalised (name/department/company) so history survives profile changes. */
@JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
@Entity
@Table(name = "placements")
public class Placement {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "student_id")
    private Student student;

    private String prn;
    private String studentName;
    private String department;
    private String college;
    private Integer passoutYear;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "company_id")
    private Company company;
    private String companyName;

    private Long opportunityId;
    private String role;
    @Enumerated(EnumType.STRING) @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.VARCHAR)
    private Enums.JobType jobType = Enums.JobType.FULL_TIME;
    private Double packageLpa;
    private Integer stipendPerMonth;
    private String location;
    private LocalDateTime joiningDate;
    /** Calendar year in which the offer was made. */
    private Integer placementYear;
    private String academicYear;
    private boolean showInGallery = true;
    private LocalDateTime createdAt = LocalDateTime.now();
    /** Set when the row came from an Excel import (Data import page), so that import can be undone. */
    @com.fasterxml.jackson.annotation.JsonIgnore
    private Long importBatchId;
    public Long getImportBatchId() { return importBatchId; }
    public void setImportBatchId(Long importBatchId) { this.importBatchId = importBatchId; }

    public Long getStudentId() { return student == null ? null : student.getId(); }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Student getStudent() { return student; }
    public void setStudent(Student student) { this.student = student; }
    public String getPrn() { return prn; }
    public void setPrn(String prn) { this.prn = prn; }
    public String getStudentName() { return studentName; }
    public void setStudentName(String studentName) { this.studentName = studentName; }
    public String getDepartment() { return department; }
    public void setDepartment(String department) { this.department = department; }
    public String getCollege() { return college; }
    public void setCollege(String college) { this.college = college; }
    public Integer getPassoutYear() { return passoutYear; }
    public void setPassoutYear(Integer passoutYear) { this.passoutYear = passoutYear; }
    public Company getCompany() { return company; }
    public void setCompany(Company company) { this.company = company; }
    public String getCompanyName() { return companyName; }
    public void setCompanyName(String companyName) { this.companyName = companyName; }
    public Long getOpportunityId() { return opportunityId; }
    public void setOpportunityId(Long opportunityId) { this.opportunityId = opportunityId; }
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
    public Integer getPlacementYear() { return placementYear; }
    public void setPlacementYear(Integer placementYear) { this.placementYear = placementYear; }
    public String getAcademicYear() { return academicYear; }
    public void setAcademicYear(String academicYear) { this.academicYear = academicYear; }
    public boolean isShowInGallery() { return showInGallery; }
    public void setShowInGallery(boolean showInGallery) { this.showInGallery = showInGallery; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
