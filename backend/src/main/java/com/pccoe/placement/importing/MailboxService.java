package com.pccoe.placement.importing;

import com.pccoe.placement.model.Enums;
import com.pccoe.placement.service.AuditService;
import com.pccoe.placement.service.SettingsService;
import com.pccoe.placement.service.StorageService;
import jakarta.mail.*;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMultipart;
import jakarta.mail.search.ComparisonTerm;
import jakarta.mail.search.ReceivedDateTerm;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.*;
import java.util.*;

/**
 * Connects a college mailbox (Gmail / Google Workspace / Outlook) over IMAP and queues placement emails for review.
 * <ul>
 *   <li>Configured from the admin UI (Settings → College inbox); the app password is stored AES-encrypted.</li>
 *   <li>Opens the folder READ-ONLY: mails are never marked as read, moved or deleted.</li>
 *   <li>Remembers the last IMAP UID it saw, so each mail is processed once; identical texts are also de-duplicated.</li>
 *   <li>Optional sender filter (e.g. only the placement cell's address or domain) and a keyword filter.</li>
 *   <li>Every imported email still waits for admin verification before students see anything.</li>
 * </ul>
 */
@Service
public class MailboxService {
    private static final Logger log = LoggerFactory.getLogger(MailboxService.class);
    private static final String P = "mailbox.";
    private static final int MAX_PER_RUN = 200;
    private static final String[] KEYWORDS = {"placement", "internship", "campus", "drive", "recruitment", "hiring", "lpa", "ctc",
            "stipend", "eligib", "register", "shortlist", "selected", "batch", "be/btech", "b.tech", "apprentice", "ppo", "t&p", "interview"};

    private final SettingsService settings;
    private final StorageService storage;
    private final ImportService imports;
    private final AuditService audit;
    private volatile boolean running;

    public MailboxService(SettingsService settings, StorageService storage, ImportService imports, AuditService audit) {
        this.settings = settings;
        this.storage = storage;
        this.imports = imports;
        this.audit = audit;
    }

    // ------------------------------------------------------------------ configuration

    public record Config(boolean enabled, String host, Integer port, boolean ssl, String username, String password,
                         String folder, String allowedSenders, String onlySince, Integer intervalMinutes, boolean keywordFilter) {}

    public Map<String, Object> view() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("enabled", bool("enabled", false));
        m.put("host", get("host", "imap.gmail.com"));
        m.put("port", Integer.parseInt(get("port", "993")));
        m.put("ssl", bool("ssl", true));
        m.put("username", get("username", ""));
        m.put("passwordSet", !get("password", "").isBlank());
        m.put("folder", get("folder", "INBOX"));
        m.put("allowedSenders", get("allowedSenders", ""));
        m.put("onlySince", get("onlySince", LocalDate.now().minusDays(30).toString()));
        m.put("intervalMinutes", Integer.parseInt(get("intervalMinutes", "10")));
        m.put("keywordFilter", bool("keywordFilter", true));
        m.put("lastRunAt", get("lastRunAt", null));
        m.put("lastResult", get("lastResult", null));
        m.put("lastError", get("lastError", null));
        m.put("lastUid", get("lastUid", null));
        return m;
    }

    public Map<String, Object> save(Config c) {
        if (c.host() != null) set("host", c.host().trim());
        if (c.port() != null) set("port", String.valueOf(c.port()));
        set("ssl", String.valueOf(c.ssl()));
        if (c.username() != null) {
            String old = get("username", "");
            if (!old.equalsIgnoreCase(c.username().trim())) resetPosition();
            set("username", c.username().trim());
        }
        if (c.password() != null && !c.password().isBlank()) set("password", storage.encryptText(c.password().replace(" ", "")));
        if (c.folder() != null) {
            if (!get("folder", "INBOX").equals(c.folder().trim())) resetPosition();
            set("folder", c.folder().trim().isEmpty() ? "INBOX" : c.folder().trim());
        }
        if (c.allowedSenders() != null) set("allowedSenders", c.allowedSenders().trim());
        if (c.onlySince() != null && !c.onlySince().isBlank()) {
            LocalDate.parse(c.onlySince()); // validates
            set("onlySince", c.onlySince());
        }
        if (c.intervalMinutes() != null) set("intervalMinutes", String.valueOf(Math.max(2, Math.min(1440, c.intervalMinutes()))));
        set("keywordFilter", String.valueOf(c.keywordFilter()));
        if (c.enabled() && (get("username", "").isBlank() || get("password", "").isBlank()))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter the email address and app password before turning sync on");
        set("enabled", String.valueOf(c.enabled()));
        audit.log("MAILBOX_SETTINGS", get("username", "") + " enabled=" + c.enabled());
        return view();
    }

    /** Disconnects the inbox and forgets the stored password. */
    public Map<String, Object> disconnect() {
        set("enabled", "false");
        set("password", "");
        resetPosition();
        audit.log("MAILBOX_DISCONNECT", get("username", ""));
        return view();
    }

    private void resetPosition() {
        set("lastUid", "");
        set("uidValidity", "");
    }

    // ------------------------------------------------------------------ connection

    private Store connect() throws MessagingException {
        String host = get("host", "imap.gmail.com"), user = get("username", ""), enc = get("password", "");
        if (user.isBlank() || enc.isBlank())
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter the email address and app password first");
        boolean ssl = bool("ssl", true);
        String protocol = ssl ? "imaps" : "imap";
        Properties props = new Properties();
        props.put("mail.store.protocol", protocol);
        props.put("mail." + protocol + ".connectiontimeout", "15000");
        props.put("mail." + protocol + ".timeout", "30000");
        if (ssl) props.put("mail.imaps.ssl.checkserveridentity", "true");
        // Fetch with BODY.PEEK so reading a mail never marks it as read in the user's inbox.
        props.put("mail." + protocol + ".peek", "true");
        Store store = Session.getInstance(props).getStore(protocol);
        store.connect(host, Integer.parseInt(get("port", ssl ? "993" : "143")), user, storage.decryptText(enc));
        return store;
    }

    public Map<String, Object> test() {
        try (Store store = connect()) {
            Folder f = store.getFolder(get("folder", "INBOX"));
            if (!f.exists()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Folder \"" + get("folder", "INBOX") + "\" was not found");
            f.open(Folder.READ_ONLY);
            int count = f.getMessageCount();
            f.close(false);
            set("lastError", "");
            return Map.of("ok", true, "messages", count, "message", "Connected. The folder has " + count + " emails.");
        } catch (AuthenticationFailedException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Sign-in failed. Use an app password (not your normal password) and check IMAP is enabled for the account.");
        } catch (MessagingException e) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Could not connect: " + rootMessage(e));
        }
    }

    // ------------------------------------------------------------------ sync

    public record SyncResult(int scanned, int imported, int duplicates, int skipped, String error) {}

    @Scheduled(fixedDelayString = "PT1M", initialDelayString = "PT45S")
    public void scheduledSync() {
        if (!bool("enabled", false)) return;
        String last = get("lastRunAt", null);
        int interval = Integer.parseInt(get("intervalMinutes", "10"));
        if (last != null && !last.isBlank() && LocalDateTime.parse(last).plusMinutes(interval).isAfter(LocalDateTime.now())) return;
        try {
            sync();
        } catch (Exception e) {
            log.warn("Mailbox sync failed: {}", e.getMessage());
        }
    }

    public synchronized SyncResult sync() {
        if (running) return new SyncResult(0, 0, 0, 0, "A sync is already running");
        running = true;
        int scanned = 0, imported = 0, duplicates = 0, skipped = 0;
        try (Store store = connect()) {
            Folder folder = store.getFolder(get("folder", "INBOX"));
            folder.open(Folder.READ_ONLY); // never changes the user's mailbox
            UIDFolder uidFolder = folder instanceof UIDFolder u ? u : null;
            String uv = uidFolder == null ? "" : String.valueOf(uidFolder.getUIDValidity());
            String lastUidStr = get("lastUid", "");
            boolean resume = uidFolder != null && !lastUidStr.isBlank() && uv.equals(get("uidValidity", ""));

            Message[] msgs;
            if (resume) {
                long lastUid = Long.parseLong(lastUidStr);
                msgs = uidFolder.getMessagesByUID(lastUid + 1, UIDFolder.MAXUID);
                // Some servers return the last message again when nothing is new.
                msgs = Arrays.stream(msgs).filter(m -> uid(uidFolder, m) > lastUid).toArray(Message[]::new);
            } else {
                Date since = Date.from(LocalDate.parse(get("onlySince", LocalDate.now().minusDays(30).toString()))
                        .atStartOfDay(ZoneId.systemDefault()).toInstant());
                msgs = folder.search(new ReceivedDateTerm(ComparisonTerm.GE, since));
            }
            Arrays.sort(msgs, Comparator.comparingInt(Message::getMessageNumber));
            if (msgs.length > MAX_PER_RUN) msgs = Arrays.copyOfRange(msgs, msgs.length - MAX_PER_RUN, msgs.length);

            List<String> senders = Arrays.stream(get("allowedSenders", "").split("[,;\\s]+"))
                    .map(s -> s.trim().toLowerCase(Locale.ROOT)).filter(s -> !s.isEmpty()).toList();
            boolean keywordFilter = bool("keywordFilter", true);
            long maxUid = resume ? Long.parseLong(lastUidStr) : 0;

            for (Message m : msgs) {
                scanned++;
                if (uidFolder != null) maxUid = Math.max(maxUid, uid(uidFolder, m));
                try {
                    String from = fromAddress(m);
                    if (!senders.isEmpty() && senders.stream().noneMatch(s -> from.contains(s))) { skipped++; continue; }
                    String subject = Optional.ofNullable(m.getSubject()).orElse("");
                    String body = text(m);
                    if (keywordFilter && !looksLikePlacement(subject + " " + body)) { skipped++; continue; }
                    LocalDateTime at = m.getReceivedDate() == null ? LocalDateTime.now()
                            : LocalDateTime.ofInstant(m.getReceivedDate().toInstant(), ZoneId.systemDefault());
                    // Placement notices sometimes carry the bold headline only in the subject.
                    String text = body.isBlank() ? subject : body;
                    ImportService.IngestResult r = imports.ingest(Enums.ImportSource.EMAIL, subject, from, text, at);
                    if (r.duplicate()) duplicates++; else imported++;
                } catch (Exception e) {
                    skipped++;
                    log.warn("Skipping email: {}", e.getMessage());
                }
            }
            folder.close(false);
            if (uidFolder != null) {
                set("uidValidity", uv);
                if (maxUid > 0) set("lastUid", String.valueOf(maxUid));
            }
            String summary = scanned + " emails checked, " + imported + " new placement emails, " + duplicates + " duplicates, " + skipped + " skipped";
            set("lastResult", summary);
            set("lastError", "");
            if (imported > 0) audit.log("MAILBOX_SYNC", summary);
            return new SyncResult(scanned, imported, duplicates, skipped, null);
        } catch (AuthenticationFailedException e) {
            return fail(scanned, imported, duplicates, skipped, "Sign-in failed. Check the app password.");
        } catch (ResponseStatusException e) {
            return fail(scanned, imported, duplicates, skipped, e.getReason());
        } catch (Exception e) {
            return fail(scanned, imported, duplicates, skipped, rootMessage(e));
        } finally {
            set("lastRunAt", LocalDateTime.now().withNano(0).toString());
            running = false;
        }
    }

    private SyncResult fail(int scanned, int imported, int duplicates, int skipped, String error) {
        set("lastError", error);
        log.warn("Mailbox sync error: {}", error);
        return new SyncResult(scanned, imported, duplicates, skipped, error);
    }

    // ------------------------------------------------------------------ helpers

    private static long uid(UIDFolder f, Message m) {
        try { return f.getUID(m); } catch (MessagingException e) { return -1; }
    }

    private static String fromAddress(Message m) throws MessagingException {
        Address[] from = m.getFrom();
        if (from == null || from.length == 0) return "";
        Address a = from[0];
        return (a instanceof InternetAddress ia ? ia.getAddress() : a.toString()).toLowerCase(Locale.ROOT);
    }

    static boolean looksLikePlacement(String s) {
        String l = s.toLowerCase(Locale.ROOT);
        int hits = 0;
        for (String k : KEYWORDS) if (l.contains(k)) hits++;
        return hits >= 2;
    }

    /** Plain text of a message; HTML is converted to text, attachments are ignored. */
    static String text(Part p) throws Exception {
        if (p.isMimeType("text/plain")) return String.valueOf(p.getContent());
        if (p.isMimeType("text/html")) return htmlToText(String.valueOf(p.getContent()));
        if (p.isMimeType("multipart/alternative")) {
            MimeMultipart mp = (MimeMultipart) p.getContent();
            String html = null;
            for (int i = 0; i < mp.getCount(); i++) {
                BodyPart bp = mp.getBodyPart(i);
                if (bp.isMimeType("text/plain")) return String.valueOf(bp.getContent());
                if (bp.isMimeType("text/html")) html = htmlToText(String.valueOf(bp.getContent()));
                else if (bp.isMimeType("multipart/*")) { String t = text(bp); if (!t.isBlank()) return t; }
            }
            return html == null ? "" : html;
        }
        if (p.isMimeType("multipart/*")) {
            MimeMultipart mp = (MimeMultipart) p.getContent();
            StringBuilder b = new StringBuilder();
            for (int i = 0; i < mp.getCount(); i++) {
                BodyPart bp = mp.getBodyPart(i);
                if (Part.ATTACHMENT.equalsIgnoreCase(bp.getDisposition())) continue;
                String t = text(bp);
                if (!t.isBlank()) { b.append(t); break; }
            }
            return b.toString();
        }
        return "";
    }

    static String htmlToText(String html) {
        return html.replaceAll("(?is)<(script|style)[^>]*>.*?</\\1>", " ")
                .replaceAll("(?i)<br\\s*/?>|</p>|</div>|</li>|</tr>|</h\\d>", "\n")
                .replaceAll("(?i)<(b|strong)>", "*").replaceAll("(?i)</(b|strong)>", "*")
                .replaceAll("(?s)<[^>]+>", " ")
                .replace("&nbsp;", " ").replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&#39;", "'")
                .replaceAll("[ \\t]+", " ").replaceAll("\\n\\s*\\n\\s*\\n+", "\n\n").trim();
    }

    private static String rootMessage(Throwable e) {
        Throwable t = e;
        while (t.getCause() != null && t.getCause() != t) t = t.getCause();
        return t.getMessage() == null ? t.getClass().getSimpleName() : t.getMessage();
    }

    private String get(String k, String def) { return settings.get(P + k, def); }
    private boolean bool(String k, boolean def) { return Boolean.parseBoolean(get(k, String.valueOf(def))); }
    private void set(String k, String v) { settings.set(P + k, v == null ? "" : v); }
}
