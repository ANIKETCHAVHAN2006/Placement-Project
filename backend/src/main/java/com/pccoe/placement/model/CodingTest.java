package com.pccoe.placement.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.persistence.*;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** A timed coding test: a few problems, a time window to start in, and a duration once started. */
@JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
@Entity
@Table(name = "coding_tests")
public class CodingTest {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, length = 150)
    private String title;
    @Column(length = 2000)
    private String instructions;
    /** Problem ids, in order (stored as text). */
    @Convert(converter = JsonConverters.StringList.class)
    @Column(length = 1000)
    private List<String> problemIds = new ArrayList<>();
    private int durationMinutes = 60;
    @Column(nullable = false)
    private LocalDateTime opensAt;
    @Column(nullable = false)
    private LocalDateTime closesAt;
    /** Empty = every branch. */
    @Convert(converter = JsonConverters.StringList.class)
    @Column(length = 1000)
    private List<String> departments = new ArrayList<>();
    /** Empty = every batch. */
    private Integer passoutYear;
    private boolean published;
    private String createdBy;
    private LocalDateTime createdAt = LocalDateTime.now();

    public boolean appliesTo(Student s) {
        if (departments != null && !departments.isEmpty() && departments.stream().noneMatch(d -> d.equalsIgnoreCase(s.getDepartment()))) return false;
        return passoutYear == null || passoutYear.equals(s.getPassoutYear());
    }

    public List<Long> problemIdList() {
        List<Long> l = new ArrayList<>();
        for (String x : getProblemIds()) try { l.add(Long.parseLong(x)); } catch (NumberFormatException ignored) {}
        return l;
    }

    public Long getId() { return id; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getInstructions() { return instructions; }
    public void setInstructions(String instructions) { this.instructions = instructions; }
    public List<String> getProblemIds() { return problemIds == null ? new ArrayList<>() : problemIds; }
    public void setProblemIds(List<String> problemIds) { this.problemIds = problemIds; }
    public int getDurationMinutes() { return durationMinutes; }
    public void setDurationMinutes(int durationMinutes) { this.durationMinutes = durationMinutes; }
    public LocalDateTime getOpensAt() { return opensAt; }
    public void setOpensAt(LocalDateTime opensAt) { this.opensAt = opensAt; }
    public LocalDateTime getClosesAt() { return closesAt; }
    public void setClosesAt(LocalDateTime closesAt) { this.closesAt = closesAt; }
    public List<String> getDepartments() { return departments == null ? new ArrayList<>() : departments; }
    public void setDepartments(List<String> departments) { this.departments = departments; }
    public Integer getPassoutYear() { return passoutYear; }
    public void setPassoutYear(Integer passoutYear) { this.passoutYear = passoutYear; }
    public boolean isPublished() { return published; }
    public void setPublished(boolean published) { this.published = published; }
    public String getCreatedBy() { return createdBy; }
    public void setCreatedBy(String createdBy) { this.createdBy = createdBy; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
