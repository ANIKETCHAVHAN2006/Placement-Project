package com.pccoe.placement.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.persistence.*;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** A training session (aptitude, soft skills, ...) whose attendance is taken by scanning a projector QR code. */
@JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
@Entity
@Table(name = "training_sessions", indexes = @Index(name = "idx_training_starts", columnList = "startsAt"))
public class TrainingSession {
    public static final List<String> CATEGORIES = List.of("APTITUDE", "SOFT_SKILLS", "TECHNICAL", "MOCK_INTERVIEW", "OTHER");

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, length = 150)
    private String title;
    @Column(nullable = false, length = 20)
    private String category = "APTITUDE";
    @Column(length = 2000)
    private String description;
    @Column(nullable = false)
    private LocalDateTime startsAt;
    @Column(nullable = false)
    private LocalDateTime endsAt;
    private String venue;
    private String trainer;
    /** Empty = every college. */
    private String college;
    /** Empty = every branch. */
    @Convert(converter = JsonConverters.StringList.class)
    @Column(length = 1000)
    private List<String> departments = new ArrayList<>();
    /** Empty = every batch. */
    private Integer passoutYear;
    /** Counts towards the minimum-attendance rule. */
    private boolean mandatory = true;
    private boolean cancelled;
    private String createdBy;
    private LocalDateTime createdAt = LocalDateTime.now();
    /** Key for the rotating QR code / attendance code. Never sent to the browser. */
    @JsonIgnore
    @Column(nullable = false, length = 64)
    private String secret;

    /** Does this session apply to the student (college, branch, batch)? */
    public boolean appliesTo(Student s) {
        if (college != null && !college.isBlank() && !college.equalsIgnoreCase(s.getCollege())) return false;
        if (departments != null && !departments.isEmpty() && departments.stream().noneMatch(d -> d.equalsIgnoreCase(s.getDepartment()))) return false;
        return passoutYear == null || passoutYear.equals(s.getPassoutYear());
    }

    public Long getId() { return id; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public LocalDateTime getStartsAt() { return startsAt; }
    public void setStartsAt(LocalDateTime startsAt) { this.startsAt = startsAt; }
    public LocalDateTime getEndsAt() { return endsAt; }
    public void setEndsAt(LocalDateTime endsAt) { this.endsAt = endsAt; }
    public String getVenue() { return venue; }
    public void setVenue(String venue) { this.venue = venue; }
    public String getTrainer() { return trainer; }
    public void setTrainer(String trainer) { this.trainer = trainer; }
    public String getCollege() { return college; }
    public void setCollege(String college) { this.college = college; }
    public List<String> getDepartments() { return departments == null ? new ArrayList<>() : departments; }
    public void setDepartments(List<String> departments) { this.departments = departments; }
    public Integer getPassoutYear() { return passoutYear; }
    public void setPassoutYear(Integer passoutYear) { this.passoutYear = passoutYear; }
    public boolean isMandatory() { return mandatory; }
    public void setMandatory(boolean mandatory) { this.mandatory = mandatory; }
    public boolean isCancelled() { return cancelled; }
    public void setCancelled(boolean cancelled) { this.cancelled = cancelled; }
    public String getCreatedBy() { return createdBy; }
    public void setCreatedBy(String createdBy) { this.createdBy = createdBy; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public String getSecret() { return secret; }
    public void setSecret(String secret) { this.secret = secret; }
}
