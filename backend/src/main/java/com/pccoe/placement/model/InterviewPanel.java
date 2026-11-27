package com.pccoe.placement.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.persistence.*;

import java.time.LocalDateTime;
import java.util.*;

/** One interview panel of a drive: room, interviewers and the faculty member looking after it. Students are assigned to panels. */
@JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
@Entity
@Table(name = "interview_panels", indexes = @Index(name = "idx_panel_opp", columnList = "opportunity_id"))
public class InterviewPanel {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false)
    private Long opportunityId;
    @Column(nullable = false, length = 60)
    private String name;
    @Enumerated(EnumType.STRING) @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.VARCHAR)
    @Column(nullable = false, length = 20)
    private Enums.ApplicationStatus round;
    private Long venueId;
    private LocalDateTime startsAt;
    /** Company interviewers, one per line. */
    @Column(length = 1000)
    private String interviewers;
    @Column(length = 150)
    private String facultyCoordinator;
    @Column(length = 500)
    private String volunteers;
    @Column(length = 500)
    private String notes;

    public Long getId() { return id; }
    public Long getOpportunityId() { return opportunityId; }
    public void setOpportunityId(Long opportunityId) { this.opportunityId = opportunityId; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public Enums.ApplicationStatus getRound() { return round; }
    public void setRound(Enums.ApplicationStatus round) { this.round = round; }
    public Long getVenueId() { return venueId; }
    public void setVenueId(Long venueId) { this.venueId = venueId; }
    public LocalDateTime getStartsAt() { return startsAt; }
    public void setStartsAt(LocalDateTime startsAt) { this.startsAt = startsAt; }
    public String getInterviewers() { return interviewers; }
    public void setInterviewers(String interviewers) { this.interviewers = interviewers; }
    public String getFacultyCoordinator() { return facultyCoordinator; }
    public void setFacultyCoordinator(String facultyCoordinator) { this.facultyCoordinator = facultyCoordinator; }
    public String getVolunteers() { return volunteers; }
    public void setVolunteers(String volunteers) { this.volunteers = volunteers; }
    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }
}
