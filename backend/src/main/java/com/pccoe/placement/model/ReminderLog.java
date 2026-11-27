package com.pccoe.placement.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.persistence.*;

import java.time.LocalDateTime;

/** Remembers which deadline reminders were already sent so each window fires once per student. */
@JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
@Entity
@Table(name = "reminder_logs",
        uniqueConstraints = @UniqueConstraint(columnNames = {"opportunity_id", "student_id", "window_key"}))
public class ReminderLog {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "opportunity_id")
    private Long opportunityId;
    @Column(name = "student_id")
    private Long studentId;
    @Column(name = "window_key")
    private String windowKey;
    private LocalDateTime sentAt = LocalDateTime.now();

    public ReminderLog() {}

    public ReminderLog(Long opportunityId, Long studentId, String windowKey) {
        this.opportunityId = opportunityId;
        this.studentId = studentId;
        this.windowKey = windowKey;
    }

    public Long getId() { return id; }
    public Long getOpportunityId() { return opportunityId; }
    public Long getStudentId() { return studentId; }
    public String getWindowKey() { return windowKey; }
    public LocalDateTime getSentAt() { return sentAt; }
}
