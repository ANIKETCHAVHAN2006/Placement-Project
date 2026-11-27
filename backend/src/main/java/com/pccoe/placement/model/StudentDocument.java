package com.pccoe.placement.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.persistence.*;

import java.time.LocalDateTime;

/** A private file in a student's document vault. Bytes live encrypted on disk, never in a public path. */
@JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
@Entity
@Table(name = "documents")
public class StudentDocument {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_id")
    private Student student;

    @Enumerated(EnumType.STRING) @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.VARCHAR)
    private Enums.DocumentCategory category;

    /** e.g. "10th Marksheet", "Semester Marksheet", "Resume" */
    private String docType;
    /** Student-facing label, e.g. "Mechanical Design Resume" */
    private String label;
    private String fileName;
    private String contentType;
    private Long sizeBytes;

    @JsonIgnore
    private String storageKey;

    @Enumerated(EnumType.STRING) @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.VARCHAR)
    private Enums.VerificationStatus verificationStatus = Enums.VerificationStatus.PENDING;

    private boolean defaultResume;
    private LocalDateTime uploadedAt = LocalDateTime.now();

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Student getStudent() { return student; }
    public void setStudent(Student student) { this.student = student; }
    public Enums.DocumentCategory getCategory() { return category; }
    public void setCategory(Enums.DocumentCategory category) { this.category = category; }
    public String getDocType() { return docType; }
    public void setDocType(String docType) { this.docType = docType; }
    public String getLabel() { return label; }
    public void setLabel(String label) { this.label = label; }
    public String getFileName() { return fileName; }
    public void setFileName(String fileName) { this.fileName = fileName; }
    public String getContentType() { return contentType; }
    public void setContentType(String contentType) { this.contentType = contentType; }
    public Long getSizeBytes() { return sizeBytes; }
    public void setSizeBytes(Long sizeBytes) { this.sizeBytes = sizeBytes; }
    public String getStorageKey() { return storageKey; }
    public void setStorageKey(String storageKey) { this.storageKey = storageKey; }
    public Enums.VerificationStatus getVerificationStatus() { return verificationStatus; }
    public void setVerificationStatus(Enums.VerificationStatus verificationStatus) { this.verificationStatus = verificationStatus; }
    public boolean isDefaultResume() { return defaultResume; }
    public void setDefaultResume(boolean defaultResume) { this.defaultResume = defaultResume; }
    public LocalDateTime getUploadedAt() { return uploadedAt; }
    public void setUploadedAt(LocalDateTime uploadedAt) { this.uploadedAt = uploadedAt; }
}
