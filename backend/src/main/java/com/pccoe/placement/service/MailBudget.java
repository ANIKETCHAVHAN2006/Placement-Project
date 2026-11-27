package com.pccoe.placement.service;

import com.pccoe.placement.model.EmailLog;
import com.pccoe.placement.repo.EmailLogRepository;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.*;

/**
 * Keeps the portal under the mail provider's sending limit (Google Workspace: about 2,000 messages per account,
 * counted over a rolling 24 hours; going over blocks the account from sending for up to a day).
 *
 * Every email is counted. Less important mail stops earlier so that there is always room left for what matters:
 * <pre>
 *   NORMAL  instant non-urgent alerts   up to 70% of the limit, then they wait for the daily summary
 *   DIGEST  daily summaries             up to 85%, the rest go out in the next hours
 *   URGENT  offers, rounds, account     up to 95%
 *   CODE    login / verification codes  always (counted, never refused)
 * </pre>
 */
@Service
public class MailBudget {
    private static final Logger log = LoggerFactory.getLogger(MailBudget.class);

    public enum Kind {
        NORMAL(0.70), DIGEST(0.85), URGENT(0.95), CODE(Double.MAX_VALUE);
        final double share;
        Kind(double share) { this.share = share; }
    }

    private final EmailLogRepository logRepo;
    private final int limit;
    private final Deque<LocalDateTime> window = new ArrayDeque<>();
    private final Map<Kind, Integer> refused = new EnumMap<>(Kind.class);
    Clock clock = Clock.systemDefaultZone();

    public MailBudget(EmailLogRepository logRepo, @Value("${app.mail.daily-limit:1800}") int limit) {
        this.logRepo = logRepo;
        this.limit = Math.max(1, limit);
    }

    /** Reload the last 24 hours after a restart, so a restart can't reset the count. */
    @PostConstruct
    void load() {
        logRepo.findBySentAtAfter(now().minusHours(24)).stream().map(EmailLog::getSentAt).sorted().forEach(window::addLast);
    }

    private LocalDateTime now() { return LocalDateTime.now(clock); }

    private void prune() {
        LocalDateTime cut = now().minusHours(24);
        while (!window.isEmpty() && window.peekFirst().isBefore(cut)) window.pollFirst();
    }

    /** Counts one email of this kind if there is room for it. Returns false (and counts nothing) if not. */
    public synchronized boolean tryReserve(Kind kind) {
        prune();
        if (kind != Kind.CODE && window.size() >= Math.floor(limit * kind.share)) {
            refused.merge(kind, 1, Integer::sum);
            return false;
        }
        LocalDateTime t = now();
        window.addLast(t);
        logRepo.save(new EmailLog(t, kind.name()));
        return true;
    }

    /** Login and verification codes: always sent, always counted. */
    public void recordCode() { tryReserve(Kind.CODE); }

    public synchronized int usedLast24h() { prune(); return window.size(); }

    // ---- delivery results, for the health check (is the mail server accepting our mail?)
    private final Deque<LocalDateTime> failures = new ArrayDeque<>();
    private LocalDateTime lastSuccess, lastFailure;
    private String lastFailureMessage;

    public synchronized void recordResult(boolean ok, String error) {
        LocalDateTime t = now();
        if (ok) { lastSuccess = t; return; }
        lastFailure = t;
        lastFailureMessage = error;
        failures.addLast(t);
        while (!failures.isEmpty() && failures.peekFirst().isBefore(t.minusHours(1))) failures.pollFirst();
    }

    public synchronized int failuresLastHour() {
        LocalDateTime cut = now().minusHours(1);
        return (int) failures.stream().filter(x -> x.isAfter(cut)).count();
    }
    public synchronized LocalDateTime getLastSuccess() { return lastSuccess; }
    public synchronized LocalDateTime getLastFailure() { return lastFailure; }
    public synchronized String getLastFailureMessage() { return lastFailureMessage; }
    public int getLimit() { return limit; }

    public Map<String, Object> usage() {
        Map<String, Long> byKind = new TreeMap<>();
        for (EmailLog e : logRepo.findBySentAtAfter(now().minusHours(24))) byKind.merge(e.getKind(), 1L, Long::sum);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("used", usedLast24h());
        m.put("limit", limit);
        m.put("byKind", byKind);
        Map<String, Integer> caps = new LinkedHashMap<>();
        for (Kind k : Kind.values()) if (k != Kind.CODE) caps.put(k.name(), (int) Math.floor(limit * k.share));
        m.put("caps", caps);
        synchronized (this) { m.put("refusedSinceStart", new TreeMap<>(refused)); }
        return m;
    }

    @Scheduled(cron = "0 15 3 * * *", zone = "Asia/Kolkata")
    public void cleanup() {
        int n = logRepo.deleteOlderThan(now().minusDays(3));
        if (n > 0) log.debug("Removed {} old email log rows", n);
    }
}
