package com.pccoe.placement.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.persistence.*;

import java.time.LocalDateTime;
import java.util.*;

/**
 * What a student adds on top of the ERP record for their resume: skills, projects, internships, certifications,
 * achievements, school marks and profile links. Sections the placement cell has verified are locked.
 */
@JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
@Entity
@Table(name = "student_profiles")
public class StudentProfile {
    public static final List<String> LOCKABLE = List.of("schooling", "projects", "internships", "certifications", "achievements");

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(unique = true, nullable = false)
    private Long studentId;

    @Column(length = 200)
    private String headline;
    @Column(length = org.hibernate.Length.LONG)
    private String summary;
    @Convert(converter = JsonConverters.StringList.class)
    @Column(length = org.hibernate.Length.LONG)
    private List<String> skills = new ArrayList<>();
    @Convert(converter = JsonConverters.MapList.class)
    @Column(length = org.hibernate.Length.LONG)
    private List<Map<String, String>> projects = new ArrayList<>();
    @Convert(converter = JsonConverters.MapList.class)
    @Column(length = org.hibernate.Length.LONG)
    private List<Map<String, String>> internships = new ArrayList<>();
    @Convert(converter = JsonConverters.MapList.class)
    @Column(length = org.hibernate.Length.LONG)
    private List<Map<String, String>> certifications = new ArrayList<>();
    @Convert(converter = JsonConverters.StringList.class)
    @Column(length = org.hibernate.Length.LONG)
    private List<String> achievements = new ArrayList<>();
    /** github, linkedin, portfolio, coding */
    @Convert(converter = JsonConverters.StringMap.class)
    @Column(length = org.hibernate.Length.LONG)
    private Map<String, String> links = new LinkedHashMap<>();
    /** tenthPercent, tenthBoard, tenthYear, twelfthPercent, twelfthBoard, twelfthYear, diplomaPercent, diplomaYear */
    @Convert(converter = JsonConverters.StringMap.class)
    @Column(length = org.hibernate.Length.LONG)
    private Map<String, String> schooling = new LinkedHashMap<>();
    /** Locked sections: section -> "verified by <user> on <date>". */
    @Convert(converter = JsonConverters.StringMap.class)
    @Column(length = org.hibernate.Length.LONG)
    private Map<String, String> verified = new LinkedHashMap<>();
    private LocalDateTime updatedAt = LocalDateTime.now();

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getStudentId() { return studentId; }
    public void setStudentId(Long studentId) { this.studentId = studentId; }
    public String getHeadline() { return headline; }
    public void setHeadline(String headline) { this.headline = headline; }
    public String getSummary() { return summary; }
    public void setSummary(String summary) { this.summary = summary; }
    public List<String> getSkills() { return skills == null ? new ArrayList<>() : skills; }
    public void setSkills(List<String> skills) { this.skills = skills; }
    public List<Map<String, String>> getProjects() { return projects == null ? new ArrayList<>() : projects; }
    public void setProjects(List<Map<String, String>> projects) { this.projects = projects; }
    public List<Map<String, String>> getInternships() { return internships == null ? new ArrayList<>() : internships; }
    public void setInternships(List<Map<String, String>> internships) { this.internships = internships; }
    public List<Map<String, String>> getCertifications() { return certifications == null ? new ArrayList<>() : certifications; }
    public void setCertifications(List<Map<String, String>> certifications) { this.certifications = certifications; }
    public List<String> getAchievements() { return achievements == null ? new ArrayList<>() : achievements; }
    public void setAchievements(List<String> achievements) { this.achievements = achievements; }
    public Map<String, String> getLinks() { return links == null ? new LinkedHashMap<>() : links; }
    public void setLinks(Map<String, String> links) { this.links = links; }
    public Map<String, String> getSchooling() { return schooling == null ? new LinkedHashMap<>() : schooling; }
    public void setSchooling(Map<String, String> schooling) { this.schooling = schooling; }
    public Map<String, String> getVerified() { return verified == null ? new LinkedHashMap<>() : verified; }
    public void setVerified(Map<String, String> verified) { this.verified = verified; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
