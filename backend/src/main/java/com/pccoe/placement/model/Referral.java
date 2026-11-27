package com.pccoe.placement.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.persistence.*;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** An opening posted by a PCCOE alumnus for juniors, shown after the placement cell approves it. */
@JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
@Entity
@Table(name = "alumni_referrals")
public class Referral {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @JsonIgnore
    private Long alumnusStudentId;
    private String alumnusName;
    private String alumnusDepartment;
    private Integer alumnusBatch;
    private String alumnusEmail;
    private boolean showEmail = false;
    private String companyName;
    private String role;
    private String location;
    @Column(length = org.hibernate.Length.LONG)
    private String description;
    @Column(length = 500)
    private String link;
    private LocalDate deadline;
    private String status = "PENDING";
    @Column(length = org.hibernate.Length.LONG)
    private String reviewNote;
    private LocalDateTime createdAt = LocalDateTime.now();

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getAlumnusStudentId() { return alumnusStudentId; }
    public void setAlumnusStudentId(Long alumnusStudentId) { this.alumnusStudentId = alumnusStudentId; }
    public String getAlumnusName() { return alumnusName; }
    public void setAlumnusName(String alumnusName) { this.alumnusName = alumnusName; }
    public String getAlumnusDepartment() { return alumnusDepartment; }
    public void setAlumnusDepartment(String alumnusDepartment) { this.alumnusDepartment = alumnusDepartment; }
    public Integer getAlumnusBatch() { return alumnusBatch; }
    public void setAlumnusBatch(Integer alumnusBatch) { this.alumnusBatch = alumnusBatch; }
    public String getAlumnusEmail() { return alumnusEmail; }
    public void setAlumnusEmail(String alumnusEmail) { this.alumnusEmail = alumnusEmail; }
    public boolean isShowEmail() { return showEmail; }
    public void setShowEmail(boolean showEmail) { this.showEmail = showEmail; }
    public String getCompanyName() { return companyName; }
    public void setCompanyName(String companyName) { this.companyName = companyName; }
    public String getRole() { return role; }
    public void setRole(String role) { this.role = role; }
    public String getLocation() { return location; }
    public void setLocation(String location) { this.location = location; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getLink() { return link; }
    public void setLink(String link) { this.link = link; }
    public LocalDate getDeadline() { return deadline; }
    public void setDeadline(LocalDate deadline) { this.deadline = deadline; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getReviewNote() { return reviewNote; }
    public void setReviewNote(String reviewNote) { this.reviewNote = reviewNote; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }

}
