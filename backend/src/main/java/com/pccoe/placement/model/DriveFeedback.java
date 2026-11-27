package com.pccoe.placement.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.persistence.*;

import java.time.LocalDateTime;

/**
 * The company's feedback after a drive: ratings of the students and of the arrangements, what students lacked
 * (employer feedback for NAAC criterion 1.4), and an optional quote the placement cell may approve for the website.
 * Asked for with a private link (only its SHA-256 is stored) or filled in from the recruiter portal.
 */
@JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
@Entity
@Table(name = "drive_feedback")
public class DriveFeedback {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, unique = true)
    private Long opportunityId;
    private Long companyId;
    @JsonIgnore
    @Column(length = 64, unique = true)
    private String tokenHash;
    private LocalDateTime requestedAt;
    @Column(length = 100)
    private String requestedBy;
    @Column(length = 200)
    private String sentTo;
    private LocalDateTime expiresAt;
    private LocalDateTime reminderSentAt;
    private LocalDateTime submittedAt;
    /** LINK or PORTAL */
    @Column(length = 10)
    private String submittedVia;
    @Column(length = 150)
    private String respondentName;
    @Column(length = 150)
    private String respondentRole;
    private Integer technical;
    private Integer communication;
    private Integer aptitude;
    private Integer attitude;
    private Integer arrangements;
    private Integer coordination;
    private Integer hospitality;
    private Integer overall;
    /** YES, MAYBE or NO */
    @Column(length = 10)
    private String wouldReturn;
    private Integer hiresNextYear;
    @Column(length = 2000)
    private String strengths;
    /** Skills students lacked / what the curriculum could add. */
    @Column(length = 2000)
    private String skillsGap;
    @Column(length = 2000)
    private String arrangementComments;
    @Column(length = 2000)
    private String suggestions;
    @Column(length = 500)
    private String quote;
    private boolean allowQuote;
    private boolean quoteApproved;
    @Column(length = 100)
    private String quoteApprovedBy;

    public Long getId() { return id; }
    public Long getOpportunityId() { return opportunityId; }
    public void setOpportunityId(Long v) { this.opportunityId = v; }
    public Long getCompanyId() { return companyId; }
    public void setCompanyId(Long v) { this.companyId = v; }
    public String getTokenHash() { return tokenHash; }
    public void setTokenHash(String v) { this.tokenHash = v; }
    public LocalDateTime getRequestedAt() { return requestedAt; }
    public void setRequestedAt(LocalDateTime v) { this.requestedAt = v; }
    public String getRequestedBy() { return requestedBy; }
    public void setRequestedBy(String v) { this.requestedBy = v; }
    public String getSentTo() { return sentTo; }
    public void setSentTo(String v) { this.sentTo = v; }
    public LocalDateTime getExpiresAt() { return expiresAt; }
    public void setExpiresAt(LocalDateTime v) { this.expiresAt = v; }
    public LocalDateTime getReminderSentAt() { return reminderSentAt; }
    public void setReminderSentAt(LocalDateTime v) { this.reminderSentAt = v; }
    public LocalDateTime getSubmittedAt() { return submittedAt; }
    public void setSubmittedAt(LocalDateTime v) { this.submittedAt = v; }
    public String getSubmittedVia() { return submittedVia; }
    public void setSubmittedVia(String v) { this.submittedVia = v; }
    public String getRespondentName() { return respondentName; }
    public void setRespondentName(String v) { this.respondentName = v; }
    public String getRespondentRole() { return respondentRole; }
    public void setRespondentRole(String v) { this.respondentRole = v; }
    public Integer getTechnical() { return technical; }
    public void setTechnical(Integer v) { this.technical = v; }
    public Integer getCommunication() { return communication; }
    public void setCommunication(Integer v) { this.communication = v; }
    public Integer getAptitude() { return aptitude; }
    public void setAptitude(Integer v) { this.aptitude = v; }
    public Integer getAttitude() { return attitude; }
    public void setAttitude(Integer v) { this.attitude = v; }
    public Integer getArrangements() { return arrangements; }
    public void setArrangements(Integer v) { this.arrangements = v; }
    public Integer getCoordination() { return coordination; }
    public void setCoordination(Integer v) { this.coordination = v; }
    public Integer getHospitality() { return hospitality; }
    public void setHospitality(Integer v) { this.hospitality = v; }
    public Integer getOverall() { return overall; }
    public void setOverall(Integer v) { this.overall = v; }
    public String getWouldReturn() { return wouldReturn; }
    public void setWouldReturn(String v) { this.wouldReturn = v; }
    public Integer getHiresNextYear() { return hiresNextYear; }
    public void setHiresNextYear(Integer v) { this.hiresNextYear = v; }
    public String getStrengths() { return strengths; }
    public void setStrengths(String v) { this.strengths = v; }
    public String getSkillsGap() { return skillsGap; }
    public void setSkillsGap(String v) { this.skillsGap = v; }
    public String getArrangementComments() { return arrangementComments; }
    public void setArrangementComments(String v) { this.arrangementComments = v; }
    public String getSuggestions() { return suggestions; }
    public void setSuggestions(String v) { this.suggestions = v; }
    public String getQuote() { return quote; }
    public void setQuote(String v) { this.quote = v; }
    public boolean isAllowQuote() { return allowQuote; }
    public void setAllowQuote(boolean v) { this.allowQuote = v; }
    public boolean isQuoteApproved() { return quoteApproved; }
    public void setQuoteApproved(boolean v) { this.quoteApproved = v; }
    public String getQuoteApprovedBy() { return quoteApprovedBy; }
    public void setQuoteApprovedBy(String v) { this.quoteApprovedBy = v; }
}
