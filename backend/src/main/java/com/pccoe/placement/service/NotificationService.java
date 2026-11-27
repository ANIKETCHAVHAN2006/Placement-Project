package com.pccoe.placement.service;

import com.pccoe.placement.model.Enums;
import com.pccoe.placement.model.Notification;
import com.pccoe.placement.model.NotificationPreference;
import com.pccoe.placement.model.Student;
import com.pccoe.placement.repo.NotificationRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.*;

/**
 * In-app notifications plus optional email. Email is sent only when spring.mail.host is configured.
 * WhatsApp: see WhatsAppNotifier for the official Business API architecture (Phase 2).
 */
@Service
public class NotificationService {
    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);

    private final NotificationRepository repo;
    private final ObjectProvider<JavaMailSender> mailSender;
    private final String from;

    public NotificationService(NotificationRepository repo, ObjectProvider<JavaMailSender> mailSender,
                               @Value("${app.mail-from}") String from) {
        this.repo = repo;
        this.mailSender = mailSender;
        this.from = from;
    }

    @org.springframework.beans.factory.annotation.Autowired
    private com.pccoe.placement.repo.NotificationPreferenceRepository prefs;
    @org.springframework.beans.factory.annotation.Autowired
    private com.pccoe.placement.notify.PushService push;
    @org.springframework.beans.factory.annotation.Autowired
    private com.pccoe.placement.notify.WhatsAppSender whatsapp;
    @Value("${app.public-url:http://localhost:5173}")
    private String publicUrl;
    private final java.util.concurrent.ExecutorService mailPool = java.util.concurrent.Executors.newFixedThreadPool(2, r -> { Thread t = new Thread(r, "mail"); t.setDaemon(true); return t; });

    @org.springframework.beans.factory.annotation.Autowired
    private MailBudget budget;
    /** Local time (Asia/Kolkata) at which the daily summary goes out. */
    @Value("${app.mail.digest-time:07:30}")
    private String digestTime;
    static final java.time.ZoneId IST = java.time.ZoneId.of("Asia/Kolkata");

    /**
     * In-app always; email and phone push in the background, following the student's settings.
     * Urgent topics (offers, rounds, account) are emailed at once. Other topics are emailed at once only if the
     * student asked for instant email and there is room in the daily email budget; otherwise they wait for the
     * daily summary.
     */
    public Notification notify(Student s, Enums.NotificationType type, String title, String message, String link) {
        return deliver(s, type, title, message, null, link);
    }

    /** Same, with wording from the message catalogue: the student gets it in their chosen language. */
    public Notification notify(Student s, Enums.NotificationType type, com.pccoe.placement.i18n.LocalizedText text, String link) {
        return deliver(s, type, text.title("en"), text.body("en"), text, link);
    }

    public void notifyAll(Collection<Student> students, Enums.NotificationType type, com.pccoe.placement.i18n.LocalizedText text, String link) {
        for (Student s : students) notify(s, type, text, link);
    }

    private Notification deliver(Student s, Enums.NotificationType type, String title, String message,
                                 com.pccoe.placement.i18n.LocalizedText text, String link) {
        Notification n = new Notification();
        n.setStudent(s);
        n.setType(type);
        n.setTitle(title);
        n.setMessage(message);
        n.setLink(link);
        if (text != null) n.setI18n(text.toJson());
        String lang = com.pccoe.placement.i18n.Messages.lang(s.getLanguage());
        String localTitle = text == null ? title : text.title(lang);
        String localMessage = text == null ? message : text.body(lang);
        NotificationPreference p = prefs == null ? new NotificationPreference() : prefs.findByStudentId(s.getId()).orElseGet(NotificationPreference::new);
        boolean wants = p.wants(type);
        String to = s.notificationEmail();
        boolean email = wants && p.isEmailEnabled() && mailConfigured() && to != null && !to.isBlank();
        boolean urgent = NotificationPreference.urgent(type);
        if (email && !urgent && p.isEmailDigest()) n.setEmailState(DIGEST);
        repo.save(n);
        if (email && n.getEmailState() == null) {
            String name = s.getName();
            Long id = n.getId();
            mailPool.submit(() -> {
                MailBudget.Kind kind = urgent ? MailBudget.Kind.URGENT : MailBudget.Kind.NORMAL;
                if (budget == null || budget.tryReserve(kind)) {
                    sendEmail(to, name, localTitle, localMessage, link, lang);
                } else if (!urgent) {
                    repo.setEmailState(List.of(id), DIGEST);   // over today's budget: goes in the next summary
                } else {
                    log.warn("Email budget nearly used up: urgent email to {} not sent (in-app and push still delivered): {}", to, title);
                }
            });
        }
        if (wants) {
            if (p.isPushEnabled() && push != null) push.sendLater(s.getId(), localTitle, localMessage, link);
            if (p.isWhatsappEnabled() && whatsapp != null) whatsapp.sendLater(s.getMobile(), localTitle, localMessage);
        }
        return n;
    }

    static final String DIGEST = "DIGEST", DIGESTED = "DIGESTED";

    public boolean mailConfigured() { return mailSender.getIfAvailable() != null; }

    /** The most recent summary time that has passed (today's, or yesterday's if it's earlier in the day). */
    LocalDateTime lastDigestMoment(java.time.ZonedDateTime nowIst) {
        java.time.LocalTime t = java.time.LocalTime.parse(digestTime);
        java.time.ZonedDateTime today = nowIst.toLocalDate().atTime(t).atZone(IST);
        java.time.ZonedDateTime moment = nowIst.isBefore(today) ? today.minusDays(1) : today;
        return moment.withZoneSameInstant(java.time.ZoneId.systemDefault()).toLocalDateTime();
    }

    /**
     * Every 15 minutes: sends one summary email per student for items that were waiting at the last summary time.
     * If the budget runs short, the remaining students are picked up in the following runs.
     */
    @org.springframework.scheduling.annotation.Scheduled(cron = "0 */15 * * * *", zone = "Asia/Kolkata")
    public int sendDigests() {
        return sendDigestsDue(lastDigestMoment(java.time.ZonedDateTime.now(IST)));
    }

    /** Sends summaries for everything that was waiting at {@code due}. */
    public int sendDigestsDue(LocalDateTime due) {
        int sent = 0;
        for (Long studentId : repo.studentsWithDigestDue(due)) {
            List<Notification> items = repo.digestItems(studentId, due);
            if (items.isEmpty()) continue;
            Student s = items.get(0).getStudent();
            NotificationPreference p = preferences(s);
            String to = s.notificationEmail();
            List<Long> ids = items.stream().map(Notification::getId).toList();
            if (!p.isEmailEnabled() || !mailConfigured() || to == null || to.isBlank()) {
                repo.setEmailState(ids, DIGESTED);   // student turned email off meanwhile: nothing to send
                continue;
            }
            if (budget != null && !budget.tryReserve(MailBudget.Kind.DIGEST)) {
                log.info("Daily summaries paused: email budget reached. The rest go out in the next runs.");
                break;
            }
            String lang = com.pccoe.placement.i18n.Messages.lang(s.getLanguage());
            if (sendRaw(to, digestSubject(items, lang), digestBody(s.getName(), items, lang))) {
                repo.setEmailState(ids, DIGESTED);
                sent++;
            }
        }
        if (sent > 0) log.info("Sent {} daily summary emails", sent);
        return sent;
    }

    static String digestSubject(List<Notification> items) { return digestSubject(items, "en"); }

    static String digestSubject(List<Notification> items, String lang) {
        return "[Placement Cell] " + (items.size() == 1 ? com.pccoe.placement.i18n.Messages.text("digest.subject.one", lang)
                : com.pccoe.placement.i18n.Messages.text("digest.subject", lang, "count", items.size()));
    }

    String digestBody(String name, List<Notification> items) { return digestBody(name, items, "en"); }

    String digestBody(String name, List<Notification> items, String lang) {
        java.util.function.Function<String, String> t = k -> com.pccoe.placement.i18n.Messages.text(k, lang);
        Map<String, List<Notification>> byGroup = new LinkedHashMap<>();
        for (String g : List.of("NEW_DRIVES", "DEADLINES", "ANNOUNCEMENTS")) byGroup.put(g, new ArrayList<>());
        for (Notification n : items) byGroup.computeIfAbsent(NotificationPreference.group(n.getType()), k -> new ArrayList<>()).add(n);
        StringBuilder b = new StringBuilder(com.pccoe.placement.i18n.Messages.text("email.greeting", lang, "name", name)).append("\n\n").append(t.apply("digest.intro")).append("\n");
        for (var e : byGroup.entrySet()) {
            if (e.getValue().isEmpty()) continue;
            String heading = List.of("NEW_DRIVES", "DEADLINES", "ANNOUNCEMENTS").contains(e.getKey()) ? t.apply("digest." + e.getKey()) : t.apply("digest.OTHER");
            b.append("\n").append(heading).append("\n").append("-".repeat(40)).append("\n");
            for (Notification n : e.getValue()) {
                String[] tm = n.localized(lang);
                b.append("* ").append(tm[0]).append("\n");
                if (tm[1] != null && !tm[1].isBlank()) b.append("  ").append(tm[1].replace("\n", "\n  ")).append("\n");
                b.append("  ").append(publicUrl).append(n.getLink() == null ? "/" : n.getLink()).append("\n\n");
            }
        }
        b.append(t.apply("digest.footer.urgent")).append("\n").append(t.apply("digest.footer.switch")).append("\n\n").append(t.apply("email.signature"));
        return b.toString();
    }

    public NotificationPreference preferences(Student s) {
        return prefs.findByStudentId(s.getId()).orElseGet(() -> { NotificationPreference p = new NotificationPreference(); p.setStudentId(s.getId()); return p; });
    }

    public NotificationPreference savePreferences(Student s, NotificationPreference in) {
        NotificationPreference p = preferences(s);
        p.setEmailEnabled(in.isEmailEnabled());
        p.setPushEnabled(in.isPushEnabled());
        p.setEmailDigest(in.isEmailDigest());
        p.setWhatsappEnabled(in.isWhatsappEnabled() && whatsapp != null && whatsapp.isEnabled());
        p.setMuted(in.getMuted().stream().filter(g -> g != null && NotificationPreference.GROUPS.contains(g) && !NotificationPreference.ALWAYS_ON.contains(g)).distinct().toList());
        return prefs.save(p);
    }

    public void notifyAll(Collection<Student> students, Enums.NotificationType type, String title, String message, String link) {
        for (Student s : students) notify(s, type, title, message, link);
    }

    private void sendEmail(String to, String name, String subject, String body, String link, String lang) {
        java.util.function.Function<String, String> t = k -> com.pccoe.placement.i18n.Messages.text(k, lang);
        sendRaw(to, "[Placement Cell] " + subject, com.pccoe.placement.i18n.Messages.text("email.greeting", lang, "name", name) + "\n\n" + body + "\n\n"
                + com.pccoe.placement.i18n.Messages.text("email.open", lang, "url", publicUrl + (link == null ? "/" : link))
                + "\n\n" + t.apply("email.settings") + "\n" + t.apply("email.signature"));
    }

    private boolean sendRaw(String to, String subject, String text) {
        JavaMailSender sender = mailSender.getIfAvailable();
        if (sender == null || to == null || to.isBlank()) {
            log.debug("Email not configured; skipping email: {}", subject);
            return false;
        }
        try {
            SimpleMailMessage m = new SimpleMailMessage();
            m.setFrom(from);
            m.setTo(to);
            m.setSubject(subject);
            m.setText(text);
            sender.send(m);
            if (budget != null) budget.recordResult(true, null);
            return true;
        } catch (Exception e) {
            log.warn("Email to {} failed: {}", to, e.getMessage());
            if (budget != null) budget.recordResult(false, e.getMessage());
            return false;
        }
    }
}
