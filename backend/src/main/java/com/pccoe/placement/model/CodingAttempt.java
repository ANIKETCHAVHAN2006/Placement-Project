package com.pccoe.placement.model;

import jakarta.persistence.*;

import java.time.LocalDateTime;

/** A student's sitting of a coding test. The deadline is fixed by the server when it starts. */
@Entity
@Table(name = "coding_attempts", uniqueConstraints = @UniqueConstraint(name = "uk_coding_attempt", columnNames = {"test_id", "student_id"}))
public class CodingAttempt {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "test_id", nullable = false)
    private Long testId;
    @Column(name = "student_id", nullable = false)
    private Long studentId;
    private LocalDateTime startedAt = LocalDateTime.now();
    @Column(nullable = false)
    private LocalDateTime deadline;
    private LocalDateTime finishedAt;

    public Long getId() { return id; }
    public Long getTestId() { return testId; }
    public void setTestId(Long testId) { this.testId = testId; }
    public Long getStudentId() { return studentId; }
    public void setStudentId(Long studentId) { this.studentId = studentId; }
    public LocalDateTime getStartedAt() { return startedAt; }
    public void setStartedAt(LocalDateTime startedAt) { this.startedAt = startedAt; }
    public LocalDateTime getDeadline() { return deadline; }
    public void setDeadline(LocalDateTime deadline) { this.deadline = deadline; }
    public LocalDateTime getFinishedAt() { return finishedAt; }
    public void setFinishedAt(LocalDateTime finishedAt) { this.finishedAt = finishedAt; }
}
