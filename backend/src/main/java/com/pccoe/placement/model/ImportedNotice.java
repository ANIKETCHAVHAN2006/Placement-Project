package com.pccoe.placement.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.persistence.*;

import java.time.LocalDateTime;

/**
 * A raw placement message (email / official WhatsApp / pasted text) plus the fields extracted from it.
 * The original text is always preserved. Nothing here reaches students until an admin verifies it.
 */
@JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
@Entity
@Table(name = "imported_notices", indexes = @Index(columnList = "contentHash"))
public class ImportedNotice {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING) @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.VARCHAR)
    private Enums.ImportSource source;

    private String subject;
    /** First line / bold headline of the message. */
    @Column(length = 600)
    private String headline;
    /** NEW_DRIVE, DRIVE_UPDATE, SHORTLIST, SELECTION, EVENT, SCHOLARSHIP, VOLUNTEER, NOTICE (admin can change it). */
    private String category;
    /** SHA-256 of the normalised message body; identical forwards are skipped. */
    @Column(length = 64)
    private String contentHash;
    /** How many times the same message was received again (forwards / reminders with identical text). */
    private Integer duplicateCount = 0;
    private String sender;
    private LocalDateTime receivedAt = LocalDateTime.now();

    @Column(length = org.hibernate.Length.LONG32)   // whole emails can be long: LONGTEXT on MySQL
    private String rawText;

    /** JSON object of extracted fields (see ExtractedNotice). Admin edits this before verifying. */
    @Column(length = org.hibernate.Length.LONG32)
    private String extractedJson;

    /** 0..1 rough confidence of the extractor. */
    private Double confidence;
    private String extractorName;

    @Enumerated(EnumType.STRING) @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.VARCHAR)
    private Enums.ImportStatus status = Enums.ImportStatus.AI_EXTRACTED;

    private Long opportunityId;
    private String reviewedBy;
    private LocalDateTime reviewedAt;
    private String reviewNotes;

    public String getHeadline() { return headline; }
    public void setHeadline(String headline) { this.headline = headline; }
    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }
    public String getContentHash() { return contentHash; }
    public void setContentHash(String contentHash) { this.contentHash = contentHash; }
    public Integer getDuplicateCount() { return duplicateCount; }
    public void setDuplicateCount(Integer duplicateCount) { this.duplicateCount = duplicateCount; }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Enums.ImportSource getSource() { return source; }
    public void setSource(Enums.ImportSource source) { this.source = source; }
    public String getSubject() { return subject; }
    public void setSubject(String subject) { this.subject = subject; }
    public String getSender() { return sender; }
    public void setSender(String sender) { this.sender = sender; }
    public LocalDateTime getReceivedAt() { return receivedAt; }
    public void setReceivedAt(LocalDateTime receivedAt) { this.receivedAt = receivedAt; }
    public String getRawText() { return rawText; }
    public void setRawText(String rawText) { this.rawText = rawText; }
    public String getExtractedJson() { return extractedJson; }
    public void setExtractedJson(String extractedJson) { this.extractedJson = extractedJson; }
    public Double getConfidence() { return confidence; }
    public void setConfidence(Double confidence) { this.confidence = confidence; }
    public String getExtractorName() { return extractorName; }
    public void setExtractorName(String extractorName) { this.extractorName = extractorName; }
    public Enums.ImportStatus getStatus() { return status; }
    public void setStatus(Enums.ImportStatus status) { this.status = status; }
    public Long getOpportunityId() { return opportunityId; }
    public void setOpportunityId(Long opportunityId) { this.opportunityId = opportunityId; }
    public String getReviewedBy() { return reviewedBy; }
    public void setReviewedBy(String reviewedBy) { this.reviewedBy = reviewedBy; }
    public LocalDateTime getReviewedAt() { return reviewedAt; }
    public void setReviewedAt(LocalDateTime reviewedAt) { this.reviewedAt = reviewedAt; }
    public String getReviewNotes() { return reviewNotes; }
    public void setReviewNotes(String reviewNotes) { this.reviewNotes = reviewNotes; }
}
