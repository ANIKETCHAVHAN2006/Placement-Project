package com.pccoe.placement.monitor;

import com.pccoe.placement.model.Enums;
import com.pccoe.placement.model.User;
import com.pccoe.placement.repo.UserRepository;
import com.pccoe.placement.service.MailBudget;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import javax.net.ssl.*;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.file.*;
import java.security.cert.X509Certificate;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Stream;

/**
 * Checks every 10 minutes that the things the placement cell depends on are working, and emails the
 * administrators when a check starts failing (again every 12 hours while it fails) and when it is fixed.
 *
 * <ul>
 *   <li><b>Database</b> answers.</li>
 *   <li><b>Backups</b>: the newest encrypted backup is less than 26 hours old (needs the backup folder mounted).</li>
 *   <li><b>Server errors</b>: not many failed requests in the last 15 minutes.</li>
 *   <li><b>Disk space</b> for uploaded documents.</li>
 *   <li><b>Email</b>: the mail server accepts our mail.</li>
 *   <li><b>Email allowance</b>: the daily limit isn't nearly used up.</li>
 *   <li><b>HTTPS certificate</b>: not close to expiring (renewal is automatic; this catches a renewal that failed).</li>
 * </ul>
 * The site being completely down can't be reported from inside it: use an outside monitor (see DEPLOY.md).
 */
@Service
public class HealthMonitor {
    private static final Logger log = LoggerFactory.getLogger(HealthMonitor.class);
    public enum Status { OK, WARN, FAIL, OFF }
    public record Check(String key, String name, Status status, String detail, LocalDateTime since) {}

    private final JdbcTemplate jdbc;
    private final ErrorCounter errors;
    private final MailBudget mail;
    private final ObjectProvider<JavaMailSender> mailSender;
    private final UserRepository users;
    private final Map<String, Check> last = new LinkedHashMap<>();
    private final Map<String, LocalDateTime> alerted = new HashMap<>();
    private LocalDateTime lastRun;
    Clock clock = Clock.system(ZoneId.of("Asia/Kolkata"));

    @Value("${app.monitor.backup-dir:}") String backupDir;
    @Value("${app.monitor.backup-max-age-hours:26}") int backupMaxAgeHours;
    @Value("${app.monitor.error-threshold:20}") int errorThreshold;
    @Value("${app.monitor.alert-emails:}") String alertEmails;
    @Value("${app.monitor.cert-check-address:}") String certAddress;
    @Value("${app.public-url:http://localhost:5173}") String publicUrl;
    @Value("${app.storage.documents-dir}") String documentsDir;
    @Value("${app.mail-from}") String from;

    public HealthMonitor(JdbcTemplate jdbc, ErrorCounter errors, MailBudget mail, ObjectProvider<JavaMailSender> mailSender, UserRepository users) {
        this.jdbc = jdbc;
        this.errors = errors;
        this.mail = mail;
        this.mailSender = mailSender;
        this.users = users;
    }

    private LocalDateTime now() { return LocalDateTime.now(clock); }

    @Scheduled(fixedDelayString = "${app.monitor.interval-ms:600000}", initialDelayString = "${app.monitor.initial-delay-ms:120000}")
    public synchronized List<Check> run() {
        List<Check> fresh = List.of(database(), backups(), serverErrors(), disk(), email(), emailAllowance(), certificate());
        for (Check c : fresh) {
            Check prev = last.get(c.key());
            LocalDateTime since = prev != null && prev.status() == c.status() ? prev.since() : now();
            Check withSince = new Check(c.key(), c.name(), c.status(), c.detail(), since);
            last.put(c.key(), withSince);
            alertIfNeeded(prev, withSince);
        }
        lastRun = now();
        return current();
    }

    public synchronized List<Check> current() { return new ArrayList<>(last.values()); }
    public synchronized LocalDateTime lastRun() { return lastRun; }

    // ------------------------------------------------------------------ checks

    Check database() {
        try {
            jdbc.queryForObject("SELECT 1", Integer.class);
            return check("database", "Database", Status.OK, "Answering");
        } catch (Exception e) {
            return check("database", "Database", Status.FAIL, "Not answering: " + e.getMessage());
        }
    }

    Check backups() {
        String name = "Backups";
        if (backupDir == null || backupDir.isBlank()) return check("backups", name, Status.OFF, "Not connected here. On the live server the nightly backup folder is checked.");
        Path daily = Path.of(backupDir, "daily");
        if (!Files.isDirectory(daily)) return check("backups", name, Status.FAIL, "No backups found in " + daily + ". Is the daily backup timer turned on?");
        try (Stream<Path> s = Files.list(daily)) {
            Optional<Path> newest = s.filter(p -> p.getFileName().toString().endsWith(".tar.age")).max(Comparator.comparing(HealthMonitor::mtime));
            if (newest.isEmpty()) return check("backups", name, Status.FAIL, "No backups yet. Run scripts/backup.sh and turn on the daily timer.");
            Instant t = mtime(newest.get());
            long hours = Duration.between(t, clock.instant()).toHours();
            String when = DateTimeFormatter.ofPattern("d MMM, h:mm a").format(t.atZone(clock.getZone()));
            if (hours >= backupMaxAgeHours) return check("backups", name, Status.FAIL, "The last backup is from " + when + " (" + hours + " hours ago). Tonight's backup may have failed: check 'journalctl -u placehub-backup'.");
            return check("backups", name, Status.OK, "Last backup " + when + ", " + humanSize(Files.size(newest.get())));
        } catch (IOException e) {
            return check("backups", name, Status.FAIL, "Can't read the backup folder: " + e.getMessage());
        }
    }

    Check serverErrors() {
        int n = errors.inLast(15);
        String name = "Server errors";
        if (n >= errorThreshold) return check("errors", name, Status.FAIL, n + " failed requests in the last 15 minutes. Check: docker compose logs backend");
        if (n >= Math.max(3, errorThreshold / 4)) return check("errors", name, Status.WARN, n + " failed requests in the last 15 minutes");
        return check("errors", name, Status.OK, n == 0 ? "None in the last 15 minutes" : n + " in the last 15 minutes");
    }

    Check disk() {
        try {
            Path p = Path.of(documentsDir).toAbsolutePath();
            while (p != null && !Files.exists(p)) p = p.getParent();
            if (p == null) return check("disk", "Disk space", Status.OFF, "Storage folder not created yet");
            FileStore fs = Files.getFileStore(p);
            long free = fs.getUsableSpace(), total = fs.getTotalSpace();
            double pct = total == 0 ? 100 : 100.0 * free / total;
            String d = humanSize(free) + " free (" + Math.round(pct) + "%)";
            if (free < 1L << 30 || pct < 5) return check("disk", "Disk space", Status.FAIL, d + ". Uploads and backups will fail soon.");
            if (free < 5L << 30 || pct < 15) return check("disk", "Disk space", Status.WARN, d);
            return check("disk", "Disk space", Status.OK, d);
        } catch (IOException e) {
            return check("disk", "Disk space", Status.WARN, "Couldn't check: " + e.getMessage());
        }
    }

    Check email() {
        String name = "Email delivery";
        if (mailSender.getIfAvailable() == null) return check("email", name, Status.OFF, "No mail server set up: only in-app and push notifications are sent.");
        int f = mail.failuresLastHour();
        LocalDateTime ok = mail.getLastSuccess();
        if (f > 0 && (ok == null || ok.isBefore(mail.getLastFailure())))
            return check("email", name, f >= 3 ? Status.FAIL : Status.WARN, f + " emails failed in the last hour: " + mail.getLastFailureMessage()
                    + ". Check the SMTP password and the Google account.");
        if (f > 0) return check("email", name, Status.WARN, f + " emails failed in the last hour, others are going through");
        return check("email", name, Status.OK, ok == null ? "Set up; nothing sent since the last restart" : "Last email sent " + DateTimeFormatter.ofPattern("d MMM, h:mm a").format(ok));
    }

    Check emailAllowance() {
        int used = mail.usedLast24h(), limit = mail.getLimit();
        int pct = (int) Math.round(100.0 * used / limit);
        String d = used + " of " + limit + " emails in the last 24 hours (" + pct + "%)";
        if (pct >= 95) return check("allowance", "Email allowance", Status.FAIL, d + ". Only login codes are going out now.");
        if (pct >= 70) return check("allowance", "Email allowance", Status.WARN, d + ". Instant alerts are moving to the daily summary.");
        return check("allowance", "Email allowance", Status.OK, d);
    }

    Check certificate() {
        String name = "HTTPS certificate";
        String host;
        try {
            URI u = URI.create(publicUrl);
            if (!"https".equals(u.getScheme())) return check("certificate", name, Status.OFF, "Not on HTTPS here (local development).");
            host = u.getHost();
        } catch (Exception e) {
            return check("certificate", name, Status.OFF, "APP_PUBLIC_URL isn't a valid address");
        }
        String address = certAddress == null || certAddress.isBlank() ? host + ":443" : certAddress;
        try {
            X509Certificate cert = fetchCertificate(address, host);
            long days = Duration.between(clock.instant(), cert.getNotAfter().toInstant()).toDays();
            String until = DateTimeFormatter.ofPattern("d MMM yyyy").format(cert.getNotAfter().toInstant().atZone(clock.getZone()));
            boolean selfSigned = cert.getIssuerX500Principal().equals(cert.getSubjectX500Principal());
            if (selfSigned) return check("certificate", name, Status.FAIL, "A temporary self-signed certificate is in use: run deploy/scripts/get-certificate.sh");
            if (days < 7) return check("certificate", name, Status.FAIL, "Expires " + until + " (" + days + " days). Automatic renewal has failed: run 'docker compose logs certbot'.");
            if (days < 21) return check("certificate", name, Status.WARN, "Expires " + until + " (" + days + " days); renewal normally happens 30 days before");
            return check("certificate", name, Status.OK, "Valid until " + until);
        } catch (Exception e) {
            return check("certificate", name, Status.WARN, "Couldn't check the certificate at " + address + ": " + e.getMessage());
        }
    }

    /** Reads the certificate the web server presents for {@code sniHost}; only its dates are used, so it isn't validated. */
    static X509Certificate fetchCertificate(String address, String sniHost) throws Exception {
        int colon = address.lastIndexOf(':');
        String h = address.substring(0, colon);
        int port = Integer.parseInt(address.substring(colon + 1));
        SSLContext ctx = SSLContext.getInstance("TLS");
        ctx.init(null, new TrustManager[]{new X509TrustManager() {
            public void checkClientTrusted(X509Certificate[] c, String a) {}
            public void checkServerTrusted(X509Certificate[] c, String a) {}
            public X509Certificate[] getAcceptedIssuers() { return new X509Certificate[0]; }
        }}, null);
        try (java.net.Socket raw = new java.net.Socket()) {
            raw.connect(new InetSocketAddress(h, port), 5000);
            raw.setSoTimeout(5000);
            try (SSLSocket s = (SSLSocket) ctx.getSocketFactory().createSocket(raw, h, port, false)) {
                SSLParameters params = s.getSSLParameters();
                params.setServerNames(List.of(new SNIHostName(sniHost)));
                s.setSSLParameters(params);
                s.startHandshake();
                return (X509Certificate) s.getSession().getPeerCertificates()[0];
            }
        }
    }

    // ------------------------------------------------------------------ alerts

    private void alertIfNeeded(Check prev, Check now) {
        boolean failing = now.status() == Status.FAIL;
        boolean wasFailing = prev != null && prev.status() == Status.FAIL;
        if (failing) {
            LocalDateTime lastAlert = alerted.get(now.key());
            if (lastAlert == null || lastAlert.isBefore(now().minusHours(12))) {
                send("[PlaceHub] Problem: " + now.name(), now.name() + " needs attention.\n\n" + now.detail()
                        + "\n\nSince: " + DateTimeFormatter.ofPattern("d MMM, h:mm a").format(now.since())
                        + "\n\nAll checks: " + publicUrl + "/admin/settings?tab=health\nYou'll get another email when it is fixed.");
                alerted.put(now.key(), now());
            }
        } else if (wasFailing && alerted.containsKey(now.key())) {
            send("[PlaceHub] Fixed: " + now.name(), now.name() + " is working again.\n\n" + now.detail());
            alerted.remove(now.key());
        }
    }

    public List<String> recipients() {
        if (alertEmails != null && !alertEmails.isBlank())
            return Arrays.stream(alertEmails.split(",")).map(String::trim).filter(x -> x.contains("@")).distinct().toList();
        return users.findByRole(Enums.Role.ADMIN).stream().filter(User::isActive).map(User::getEmail)
                .filter(e -> e != null && e.contains("@")).distinct().toList();
    }

    /** Sends an alert to every recipient. Alerts always go out, like login codes. */
    public int send(String subject, String body) {
        log.warn("{}: {}", subject, body.lines().findFirst().orElse(""));
        JavaMailSender sender = mailSender.getIfAvailable();
        List<String> to = recipients();
        if (sender == null || to.isEmpty()) return 0;
        int sent = 0;
        for (String r : to) {
            try {
                mail.recordCode();
                SimpleMailMessage m = new SimpleMailMessage();
                m.setFrom(from);
                m.setTo(r);
                m.setSubject(subject);
                m.setText(body + "\n\n-- PlaceHub health check");
                sender.send(m);
                mail.recordResult(true, null);
                sent++;
            } catch (Exception e) {
                mail.recordResult(false, e.getMessage());
                log.error("Could not send alert to {}: {}", r, e.getMessage());
            }
        }
        return sent;
    }

    // ------------------------------------------------------------------ helpers

    private Check check(String key, String name, Status s, String detail) { return new Check(key, name, s, detail, null); }

    private static Instant mtime(Path p) {
        try { return Files.getLastModifiedTime(p).toInstant(); } catch (IOException e) { return Instant.EPOCH; }
    }

    static String humanSize(long b) {
        if (b >= 1L << 30) return String.format("%.1f GB", b / (double) (1L << 30));
        if (b >= 1L << 20) return String.format("%.0f MB", b / (double) (1L << 20));
        return String.format("%.0f KB", b / 1024.0);
    }
}
