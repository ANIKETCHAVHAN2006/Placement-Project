package com.pccoe.placement.model;

import jakarta.persistence.*;

import java.time.LocalDateTime;

/** One email sent (or about to be sent) by the portal. Used to stay under the mail provider's daily limit. */
@Entity
@Table(name = "email_log", indexes = @Index(name = "idx_email_log_sent", columnList = "sentAt"))
public class EmailLog {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false)
    private LocalDateTime sentAt;
    @Column(nullable = false, length = 20)
    private String kind;

    public EmailLog() {}
    public EmailLog(LocalDateTime sentAt, String kind) { this.sentAt = sentAt; this.kind = kind; }
    public Long getId() { return id; }
    public LocalDateTime getSentAt() { return sentAt; }
    public String getKind() { return kind; }
}
