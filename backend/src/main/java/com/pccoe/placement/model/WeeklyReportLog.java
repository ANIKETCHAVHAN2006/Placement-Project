package com.pccoe.placement.model;

import jakarta.persistence.*;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** One weekly report email: to whom, for which week, and whether it went out. Stops the Monday job sending twice. */
@Entity
@Table(name = "weekly_report_log", indexes = @Index(name = "idx_weekly_report_week", columnList = "week_start, contact_id"))
public class WeeklyReportLog {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false)
    private LocalDate weekStart;
    private Long contactId;
    @Column(length = 200)
    private String email;
    @Column(length = 100)
    private String department;
    private LocalDateTime sentAt = LocalDateTime.now();
    private boolean ok;
    /** Sent by hand ("Send now") rather than by the Monday job. */
    private boolean manual;
    @Column(length = 300)
    private String error;

    public Long getId() { return id; }
    public LocalDate getWeekStart() { return weekStart; }
    public void setWeekStart(LocalDate v) { this.weekStart = v; }
    public Long getContactId() { return contactId; }
    public void setContactId(Long v) { this.contactId = v; }
    public String getEmail() { return email; }
    public void setEmail(String v) { this.email = v; }
    public String getDepartment() { return department; }
    public void setDepartment(String v) { this.department = v; }
    public LocalDateTime getSentAt() { return sentAt; }
    public void setSentAt(LocalDateTime v) { this.sentAt = v; }
    public boolean isOk() { return ok; }
    public void setOk(boolean v) { this.ok = v; }
    public boolean isManual() { return manual; }
    public void setManual(boolean v) { this.manual = v; }
    public String getError() { return error; }
    public void setError(String v) { this.error = v; }
}
