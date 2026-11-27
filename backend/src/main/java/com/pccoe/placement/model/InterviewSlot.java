package com.pccoe.placement.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.persistence.*;

import java.time.LocalDateTime;

/** A bookable time slot for one round of a drive (e.g. technical interviews, 10:00-10:30, Lab 3, 4 seats). */
@JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
@Entity
@Table(name = "interview_slots")
public class InterviewSlot {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long opportunityId;
    /** Only students currently at this stage can book. */
    @Enumerated(EnumType.STRING) @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.VARCHAR)
    private Enums.ApplicationStatus round;
    private LocalDateTime startsAt;
    private LocalDateTime endsAt;
    private String venue;
    private int capacity = 1;
    private int booked;
    /** Optimistic locking so two students can't take the last seat at once. */
    @Version
    private long version;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getOpportunityId() { return opportunityId; }
    public void setOpportunityId(Long opportunityId) { this.opportunityId = opportunityId; }
    public Enums.ApplicationStatus getRound() { return round; }
    public void setRound(Enums.ApplicationStatus round) { this.round = round; }
    public LocalDateTime getStartsAt() { return startsAt; }
    public void setStartsAt(LocalDateTime startsAt) { this.startsAt = startsAt; }
    public LocalDateTime getEndsAt() { return endsAt; }
    public void setEndsAt(LocalDateTime endsAt) { this.endsAt = endsAt; }
    public String getVenue() { return venue; }
    public void setVenue(String venue) { this.venue = venue; }
    public int getCapacity() { return capacity; }
    public void setCapacity(int capacity) { this.capacity = capacity; }
    public int getBooked() { return booked; }
    public void setBooked(int booked) { this.booked = booked; }
    public long getVersion() { return version; }
    public void setVersion(long version) { this.version = version; }
    public boolean isFull() { return booked >= capacity; }
}
