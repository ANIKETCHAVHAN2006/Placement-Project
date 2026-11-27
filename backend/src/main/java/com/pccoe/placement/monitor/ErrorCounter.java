package com.pccoe.placement.monitor;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;

/** Counts server errors (HTTP 5xx and unhandled exceptions) so a sudden rise can be reported. */
@Component
public class ErrorCounter extends OncePerRequestFilter {
    private final Deque<Instant> errors = new ArrayDeque<>();
    Clock clock = Clock.systemUTC();

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain) throws ServletException, IOException {
        try {
            chain.doFilter(req, res);
        } catch (IOException | ServletException | RuntimeException e) {
            record();
            throw e;
        }
        // The health endpoint answers 503 when the database is down; that has its own check.
        if (res.getStatus() >= 500 && !req.getRequestURI().equals("/api/public/health")) record();
    }

    public synchronized void record() { errors.addLast(clock.instant()); prune(); }

    /** Server errors in the last {@code minutes} minutes. */
    public synchronized int inLast(int minutes) {
        prune();
        Instant cut = clock.instant().minusSeconds(minutes * 60L);
        return (int) errors.stream().filter(t -> t.isAfter(cut)).count();
    }

    private void prune() {
        Instant cut = clock.instant().minusSeconds(24 * 3600);
        while (!errors.isEmpty() && errors.peekFirst().isBefore(cut)) errors.pollFirst();
    }
}
