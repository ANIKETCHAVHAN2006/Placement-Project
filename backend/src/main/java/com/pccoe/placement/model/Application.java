package com.pccoe.placement.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.persistence.*;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

@JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
@Entity
@Table(name = "applications",
        uniqueConstraints = @UniqueConstraint(columnNames = {"student_id", "opportunity_id"}))
public class Application {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "student_id")
    private Student student;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "opportunity_id")
    private Opportunity opportunity;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "resume_id")
    private StudentDocument resume;

    @Enumerated(EnumType.STRING) @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.VARCHAR)
    private Enums.ApplicationStatus status = Enums.ApplicationStatus.REGISTERED;

    /** Marks whether the student actually appeared for the test/interview (coordinator-updated). */
    private Boolean appeared;

    private String remarks;

    /** Drive-day check-in (QR pass scanned or PRN entered at the venue). */
    private LocalDateTime checkedInAt;
    private String checkedInBy;
    /** Interview slot the student booked, if the drive uses slots. */
    private Long slotId;
    /** Interview panel the placement cell assigned the student to (drive planning). */
    private Long panelId;

    /** Answers to the drive's registration questions, keyed by question id. */
    @Convert(converter = JsonConverters.StringMap.class)
    @Column(length = org.hibernate.Length.LONG)
    private Map<String, String> answers = new LinkedHashMap<>();
    private LocalDateTime appliedAt = LocalDateTime.now();
    private LocalDateTime updatedAt = LocalDateTime.now();

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Student getStudent() { return student; }
    public void setStudent(Student student) { this.student = student; }
    public Opportunity getOpportunity() { return opportunity; }
    public void setOpportunity(Opportunity opportunity) { this.opportunity = opportunity; }
    public StudentDocument getResume() { return resume; }
    public void setResume(StudentDocument resume) { this.resume = resume; }
    public Enums.ApplicationStatus getStatus() { return status; }
    public void setStatus(Enums.ApplicationStatus status) { this.status = status; }
    public Boolean getAppeared() { return appeared; }
    public void setAppeared(Boolean appeared) { this.appeared = appeared; }
    public String getRemarks() { return remarks; }
    public void setRemarks(String remarks) { this.remarks = remarks; }
    public LocalDateTime getAppliedAt() { return appliedAt; }
    public void setAppliedAt(LocalDateTime appliedAt) { this.appliedAt = appliedAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
    public Map<String, String> getAnswers() { return answers == null ? new LinkedHashMap<>() : answers; }
    public void setAnswers(Map<String, String> answers) { this.answers = answers; }
    public LocalDateTime getCheckedInAt() { return checkedInAt; }
    public void setCheckedInAt(LocalDateTime checkedInAt) { this.checkedInAt = checkedInAt; }
    public String getCheckedInBy() { return checkedInBy; }
    public void setCheckedInBy(String checkedInBy) { this.checkedInBy = checkedInBy; }
    public Long getSlotId() { return slotId; }
    public void setSlotId(Long slotId) { this.slotId = slotId; }
    public Long getPanelId() { return panelId; }
    public void setPanelId(Long panelId) { this.panelId = panelId; }
}
