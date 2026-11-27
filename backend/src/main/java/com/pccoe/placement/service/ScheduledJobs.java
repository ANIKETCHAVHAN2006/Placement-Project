package com.pccoe.placement.service;

import com.pccoe.placement.i18n.LocalizedText;
import com.pccoe.placement.i18n.Msg;
import com.pccoe.placement.model.*;
import com.pccoe.placement.repo.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * - Publishes opportunities whose scheduled publication time has arrived.
 * - Closes opportunities whose registration deadline has passed.
 * - Sends deadline reminders (7 days, 3 days, 24 hours, 2 hours) to eligible students who have NOT registered.
 */
@Component
public class ScheduledJobs {
    private static final Logger log = LoggerFactory.getLogger(ScheduledJobs.class);

    record Window(String key, Duration before, String message) {}

    private static final List<Window> WINDOWS = List.of(
            new Window("2H", Duration.ofHours(2), "Registration closes soon."),
            new Window("24H", Duration.ofHours(24), "Registration closes tomorrow."),
            new Window("3D", Duration.ofDays(3), "Registration closes in 3 days."),
            new Window("7D", Duration.ofDays(7), "Registration closes in 7 days."));

    private final OpportunityRepository opportunities;
    private final OpportunityService opportunityService;
    private final ApplicationRepository applications;
    private final ReminderLogRepository reminders;
    private final NotificationService notifications;

    public ScheduledJobs(OpportunityRepository opportunities, OpportunityService opportunityService,
                         ApplicationRepository applications, ReminderLogRepository reminders,
                         NotificationService notifications) {
        this.opportunities = opportunities;
        this.opportunityService = opportunityService;
        this.applications = applications;
        this.reminders = reminders;
        this.notifications = notifications;
    }

    @org.springframework.beans.factory.annotation.Autowired
    private OfferService offerService;

    /** Offer deadlines: reminder a day before, then unanswered offers expire. */
    @Scheduled(fixedDelayString = "PT5M", initialDelayString = "PT30S")
    public void offerDeadlines() {
        int expired = offerService.sweep();
        if (expired > 0) log.info("{} unanswered offers expired", expired);
    }

    @Scheduled(fixedDelayString = "PT1M", initialDelayString = "PT20S")
    public void publishScheduled() {
        for (Opportunity o : opportunities.findByStatusAndPublishAtBefore(Enums.OpportunityStatus.SCHEDULED, LocalDateTime.now())) {
            log.info("Publishing scheduled opportunity #{}", o.getId());
            opportunityService.publish(o.getId());
        }
    }

    @Scheduled(fixedDelayString = "PT5M", initialDelayString = "PT30S")
    @Transactional
    public void closeExpired() {
        for (Opportunity o : opportunities.findByStatusAndRegistrationDeadlineBefore(Enums.OpportunityStatus.PUBLISHED,
                LocalDateTime.now().minusDays(1))) {
            // keep visible as CLOSED so students still see schedules/results
            o.setStatus(Enums.OpportunityStatus.CLOSED);
            opportunities.save(o);
        }
    }

    @Scheduled(fixedDelayString = "PT10M", initialDelayString = "PT1M")
    @Transactional
    public void deadlineReminders() {
        LocalDateTime now = LocalDateTime.now();
        for (Opportunity o : opportunities.findByStatusOrderByRegistrationDeadlineAsc(Enums.OpportunityStatus.PUBLISHED)) {
            LocalDateTime dl = o.getRegistrationDeadline();
            if (dl == null || dl.isBefore(now)) continue;
            Duration left = Duration.between(now, dl);
            // The tightest window we are inside of (e.g. 20h left -> "24H").
            Window w = WINDOWS.stream().filter(x -> left.compareTo(x.before()) <= 0).findFirst().orElse(null);
            if (w == null) continue;
            Set<Long> registered = new HashSet<>();
            applications.findByOpportunityIdOrderByAppliedAtAsc(o.getId()).forEach(a -> registered.add(a.getStudent().getId()));
            int sent = 0;
            for (Student s : opportunityService.eligibleStudents(o)) {
                if (registered.contains(s.getId())) continue;
                if (reminders.existsByOpportunityIdAndStudentIdAndWindowKey(o.getId(), s.getId(), w.key())) continue;
                reminders.save(new ReminderLog(o.getId(), s.getId(), w.key()));
                notifications.notify(s, Enums.NotificationType.DEADLINE,
                        LocalizedText.of(Msg.of("deadline.title." + w.key(), "company", o.getCompany().getName()),
                                Msg.of("seg.role", "role", o.getRole()), Msg.of("seg.registerBy", "deadline", dl.truncatedTo(java.time.temporal.ChronoUnit.MINUTES).toString())),
                        "/opportunities/" + o.getId());
                sent++;
            }
            if (sent > 0) log.info("Sent {} '{}' reminders for opportunity #{}", sent, w.key(), o.getId());
        }
    }
}
