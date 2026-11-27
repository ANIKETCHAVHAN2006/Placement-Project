package com.pccoe.placement.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.persistence.*;

import java.util.*;

/** How a student wants alerts: email and phone push on/off, and topic groups they've muted. In-app notifications always stay on. */
@JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
@Entity
@Table(name = "notification_preferences")
public class NotificationPreference {
    /** Topic groups. OFFERS and ACCOUNT can't be muted. */
    public static final List<String> GROUPS = List.of("NEW_DRIVES", "DEADLINES", "ROUNDS", "OFFERS", "ANNOUNCEMENTS", "ACCOUNT");
    public static final Set<String> ALWAYS_ON = Set.of("OFFERS", "ACCOUNT");

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(unique = true, nullable = false)
    private Long studentId;
    private boolean emailEnabled = true;
    private boolean pushEnabled = true;
    /**
     * true (default): new drives, deadline reminders and announcements arrive as one email a day.
     * Offers, rounds and account messages are always emailed at once.
     */
    @Column(nullable = false)
    private boolean emailDigest = true;
    /** Off by default: WhatsApp alerts are opt-in. */
    private boolean whatsappEnabled;
    @Convert(converter = JsonConverters.StringList.class)
    @Column(length = 500)
    private List<String> muted = new ArrayList<>();

    public static String group(Enums.NotificationType t) {
        return switch (t) {
            case NEW_OPPORTUNITY, NEW_INTERNSHIP -> "NEW_DRIVES";
            case DEADLINE -> "DEADLINES";
            case TEST_SCHEDULED, INTERVIEW_SCHEDULED, SHORTLISTED, REJECTED, STATUS_UPDATE -> "ROUNDS";
            case SELECTED, OFFER, JOINING -> "OFFERS";
            case ANNOUNCEMENT -> "ANNOUNCEMENTS";
            case DEBARMENT, HELPDESK -> "ACCOUNT";
        };
    }

    /** Groups that may wait for the daily summary. Everything else is time-critical and emailed at once. */
    public static final Set<String> DIGESTIBLE = Set.of("NEW_DRIVES", "DEADLINES", "ANNOUNCEMENTS");

    public static boolean urgent(Enums.NotificationType t) { return !DIGESTIBLE.contains(group(t)); }

    public boolean isEmailDigest() { return emailDigest; }
    public void setEmailDigest(boolean emailDigest) { this.emailDigest = emailDigest; }

    public boolean wants(Enums.NotificationType t) {
        String g = group(t);
        return ALWAYS_ON.contains(g) || !getMuted().contains(g);
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getStudentId() { return studentId; }
    public void setStudentId(Long studentId) { this.studentId = studentId; }
    public boolean isEmailEnabled() { return emailEnabled; }
    public void setEmailEnabled(boolean emailEnabled) { this.emailEnabled = emailEnabled; }
    public boolean isPushEnabled() { return pushEnabled; }
    public void setPushEnabled(boolean pushEnabled) { this.pushEnabled = pushEnabled; }
    public boolean isWhatsappEnabled() { return whatsappEnabled; }
    public void setWhatsappEnabled(boolean whatsappEnabled) { this.whatsappEnabled = whatsappEnabled; }
    public List<String> getMuted() { return muted == null ? new ArrayList<>() : muted; }
    public void setMuted(List<String> muted) { this.muted = muted; }
}
