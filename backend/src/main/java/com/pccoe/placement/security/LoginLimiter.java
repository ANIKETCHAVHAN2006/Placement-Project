package com.pccoe.placement.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Brute-force protection for logins and code entry. Failures are counted per account and per IP address in a
 * sliding window; reaching the limit locks that key for a while. (In-memory: fine for a single server; use a
 * shared store such as Redis if the app is ever run on several servers.)
 */
@Component
public class LoginLimiter {
    private final int accountLimit;
    private final int ipLimit;
    private final Duration window;
    private final Duration lockFor;
    private final Map<String, Deque<Instant>> failures = new ConcurrentHashMap<>();
    private final Map<String, Instant> lockedUntil = new ConcurrentHashMap<>();

    public LoginLimiter(@Value("${app.auth.lockout.account-attempts:5}") int accountLimit,
                        @Value("${app.auth.lockout.ip-attempts:30}") int ipLimit,
                        @Value("${app.auth.lockout.minutes:15}") int minutes) {
        this.accountLimit = accountLimit;
        this.ipLimit = ipLimit;
        this.window = Duration.ofMinutes(minutes);
        this.lockFor = Duration.ofMinutes(minutes);
    }

    private static String acct(String account) { return "a:" + (account == null ? "" : account.trim().toLowerCase(Locale.ROOT)); }
    private static String ip(String ip) { return "i:" + ip; }

    /** Throws 429 if the account or the IP is currently locked. */
    public void check(String account, String ipAddr) {
        for (String k : new String[]{acct(account), ip(ipAddr)}) {
            Instant until = lockedUntil.get(k);
            if (until != null && until.isAfter(Instant.now())) {
                long mins = Math.max(1, Duration.between(Instant.now(), until).toMinutes() + 1);
                throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                        "Too many failed attempts. Try again in " + mins + (mins == 1 ? " minute." : " minutes."));
            }
            if (until != null) lockedUntil.remove(k);
        }
    }

    public void failure(String account, String ipAddr) {
        record(acct(account), accountLimit);
        record(ip(ipAddr), ipLimit);
    }

    public void success(String account) {
        failures.remove(acct(account));
        lockedUntil.remove(acct(account));
    }

    private void record(String key, int limit) {
        Instant now = Instant.now();
        Deque<Instant> q = failures.computeIfAbsent(key, k -> new ArrayDeque<>());
        synchronized (q) {
            q.addLast(now);
            while (!q.isEmpty() && q.peekFirst().isBefore(now.minus(window))) q.pollFirst();
            if (q.size() >= limit) {
                lockedUntil.put(key, now.plus(lockFor));
                q.clear();
            }
        }
    }
}
