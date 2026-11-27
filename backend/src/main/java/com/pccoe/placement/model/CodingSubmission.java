package com.pccoe.placement.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;

import java.time.LocalDateTime;

/** One judged submission: the code, the language and how many tests it passed. */
@Entity
@Table(name = "coding_submissions", indexes = {
        @Index(name = "idx_coding_sub_student", columnList = "student_id, problem_id"),
        @Index(name = "idx_coding_sub_attempt", columnList = "attempt_id")})
public class CodingSubmission {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "problem_id", nullable = false)
    private Long problemId;
    @Column(name = "student_id", nullable = false)
    private Long studentId;
    @Column(name = "attempt_id")
    private Long attemptId;
    @Column(nullable = false, length = 10)
    private String language;
    @JsonIgnore
    @Column(length = org.hibernate.Length.LONG32)
    private String code;
    /** ACCEPTED, WRONG_ANSWER, TIME_LIMIT, MEMORY_LIMIT, OUTPUT_LIMIT, RUNTIME_ERROR, COMPILE_ERROR */
    @Column(nullable = false, length = 20)
    private String verdict;
    private int passed;
    private int total;
    private int timeMs;
    private LocalDateTime createdAt = LocalDateTime.now();

    public Long getId() { return id; }
    public Long getProblemId() { return problemId; }
    public void setProblemId(Long problemId) { this.problemId = problemId; }
    public Long getStudentId() { return studentId; }
    public void setStudentId(Long studentId) { this.studentId = studentId; }
    public Long getAttemptId() { return attemptId; }
    public void setAttemptId(Long attemptId) { this.attemptId = attemptId; }
    public String getLanguage() { return language; }
    public void setLanguage(String language) { this.language = language; }
    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getVerdict() { return verdict; }
    public void setVerdict(String verdict) { this.verdict = verdict; }
    public int getPassed() { return passed; }
    public void setPassed(int passed) { this.passed = passed; }
    public int getTotal() { return total; }
    public void setTotal(int total) { this.total = total; }
    public int getTimeMs() { return timeMs; }
    public void setTimeMs(int timeMs) { this.timeMs = timeMs; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
