package com.pccoe.placement.model;

import jakarta.persistence.*;

import java.time.LocalDateTime;

/** A student marked present at a training session. */
@Entity
@Table(name = "training_attendance",
        uniqueConstraints = @UniqueConstraint(name = "uk_training_attendance", columnNames = {"session_id", "student_id"}),
        indexes = @Index(name = "idx_training_attendance_student", columnList = "student_id"))
public class TrainingAttendance {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "session_id", nullable = false)
    private Long sessionId;
    @Column(name = "student_id", nullable = false)
    private Long studentId;
    private LocalDateTime markedAt = LocalDateTime.now();
    /** QR, CODE or STAFF */
    @Column(length = 10)
    private String method;
    private String markedBy;

    public TrainingAttendance() {}
    public TrainingAttendance(Long sessionId, Long studentId, String method, String markedBy) {
        this.sessionId = sessionId; this.studentId = studentId; this.method = method; this.markedBy = markedBy;
    }
    public Long getId() { return id; }
    public Long getSessionId() { return sessionId; }
    public Long getStudentId() { return studentId; }
    public LocalDateTime getMarkedAt() { return markedAt; }
    public String getMethod() { return method; }
    public String getMarkedBy() { return markedBy; }
}
