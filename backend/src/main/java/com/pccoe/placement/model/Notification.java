package com.pccoe.placement.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.persistence.*;

import java.time.LocalDateTime;

@JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
@Entity
@Table(name = "notifications", indexes = {@Index(columnList = "student_id"), @Index(name = "idx_notifications_email_state", columnList = "emailState")})
public class Notification {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_id")
    private Student student;

    @Enumerated(EnumType.STRING) @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.VARCHAR)
    private Enums.NotificationType type;
    private String title;
    @Column(length = org.hibernate.Length.LONG)
    private String message;
    /** Front-end route to open, e.g. /opportunities/12 */
    private String link;
    private boolean readFlag;
    private LocalDateTime createdAt = LocalDateTime.now();
    /** null = no email waiting; DIGEST = waiting for the daily summary; DIGESTED = included in a summary. */
    @JsonIgnore
    @Column(length = 16)
    private String emailState;

    /** Translatable form of the title and message (see i18n.LocalizedText); empty for text typed by staff. */
    @JsonIgnore
    @Column(length = org.hibernate.Length.LONG)
    private String i18n;

    public String getI18n() { return i18n; }
    public void setI18n(String i18n) { this.i18n = i18n; }

    /** Title and message in the given language (English text as stored when there is no translatable form). */
    public String[] localized(String lang) {
        com.pccoe.placement.i18n.LocalizedText t = com.pccoe.placement.i18n.LocalizedText.fromJson(i18n);
        return t == null ? new String[]{title, message} : new String[]{t.title(lang), t.body(lang)};
    }

    public String getEmailState() { return emailState; }
    public void setEmailState(String emailState) { this.emailState = emailState; }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Student getStudent() { return student; }
    public void setStudent(Student student) { this.student = student; }
    public Enums.NotificationType getType() { return type; }
    public void setType(Enums.NotificationType type) { this.type = type; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getMessage() { return message; }
    public void setMessage(String message) { this.message = message; }
    public String getLink() { return link; }
    public void setLink(String link) { this.link = link; }
    public boolean isReadFlag() { return readFlag; }
    public void setReadFlag(boolean readFlag) { this.readFlag = readFlag; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
