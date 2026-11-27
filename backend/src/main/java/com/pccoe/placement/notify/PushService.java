package com.pccoe.placement.notify;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pccoe.placement.model.PushSubscription;
import com.pccoe.placement.model.Student;
import com.pccoe.placement.repo.PushSubscriptionRepository;
import com.pccoe.placement.service.SettingsService;
import com.pccoe.placement.service.StorageService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigInteger;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.PrivateKey;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECPrivateKeySpec;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Sends phone/desktop push notifications. Keys (VAPID) are generated on first use and kept in the settings table,
 * the private key encrypted. Subscriptions are only accepted for the browsers' official push services, so the
 * server never posts to an address a user made up.
 */
@Service
public class PushService {
    private static final Logger log = LoggerFactory.getLogger(PushService.class);
    static final List<String> PUSH_HOSTS = List.of("fcm.googleapis.com", "android.googleapis.com", "updates.push.services.mozilla.com",
            "push.services.mozilla.com", "notify.windows.com", "push.apple.com");

    /** How a push request leaves the server; tests replace it. */
    public interface Transport { int post(String endpoint, Map<String, String> headers, byte[] body) throws Exception; }

    private final PushSubscriptionRepository subs;
    private final SettingsService settings;
    private final StorageService storage;
    private final ObjectMapper json = new ObjectMapper();
    private final ExecutorService pool = Executors.newFixedThreadPool(4, r -> { Thread t = new Thread(r, "push"); t.setDaemon(true); return t; });
    private final boolean enabled;
    private final String subject;
    private final String envPublic;
    private final String envPrivate;
    private volatile PrivateKey vapidPrivate;
    private volatile byte[] vapidPublic;
    private Transport transport;

    public PushService(PushSubscriptionRepository subs, SettingsService settings, StorageService storage,
                       @Value("${app.push.enabled:true}") boolean enabled,
                       @Value("${app.push.subject:mailto:${app.mail-from}}") String subject,
                       @Value("${app.push.vapid-public-key:}") String envPublic,
                       @Value("${app.push.vapid-private-key:}") String envPrivate) {
        this.subs = subs;
        this.settings = settings;
        this.storage = storage;
        this.enabled = enabled;
        this.subject = subject;
        this.envPublic = envPublic;
        this.envPrivate = envPrivate;
        HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
        this.transport = (endpoint, headers, body) -> {
            HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(endpoint)).timeout(Duration.ofSeconds(15)).POST(HttpRequest.BodyPublishers.ofByteArray(body));
            headers.forEach(b::header);
            return http.send(b.build(), HttpResponse.BodyHandlers.discarding()).statusCode();
        };
    }

    public void setTransport(Transport t) { this.transport = t; }
    public boolean isEnabled() { return enabled; }

    // ------------------------------------------------------------------ keys

    private synchronized void loadKeys() {
        if (vapidPrivate != null) return;
        try {
            if (!envPublic.isBlank() && !envPrivate.isBlank()) {
                vapidPublic = WebPush.unb64(envPublic);
                byte[] d = WebPush.unb64(envPrivate);
                vapidPrivate = d.length == 32
                        ? KeyFactory.getInstance("EC").generatePrivate(new ECPrivateKeySpec(new BigInteger(1, d), WebPush.p256()))
                        : WebPush.privateFromPkcs8(d);
                return;
            }
            String pub = settings.get("push.vapidPublic", "");
            String priv = settings.get("push.vapidPrivate", "");
            if (pub.isBlank() || priv.isBlank()) {
                KeyPair kp = WebPush.newKeyPair();
                pub = WebPush.b64(WebPush.raw((ECPublicKey) kp.getPublic()));
                priv = storage.encryptText(WebPush.b64(kp.getPrivate().getEncoded()));
                settings.set("push.vapidPublic", pub);
                settings.set("push.vapidPrivate", priv);
                log.info("Generated Web Push (VAPID) keys");
            }
            vapidPublic = WebPush.unb64(pub);
            vapidPrivate = WebPush.privateFromPkcs8(WebPush.unb64(storage.decryptText(priv)));
        } catch (Exception e) {
            throw new IllegalStateException("Could not load Web Push keys", e);
        }
    }

    public String publicKey() {
        if (!enabled) return null;
        loadKeys();
        return WebPush.b64(vapidPublic);
    }

    // ------------------------------------------------------------------ subscriptions

    static boolean allowedEndpoint(String endpoint) {
        try {
            URI u = URI.create(endpoint);
            if (!"https".equals(u.getScheme()) || u.getHost() == null || u.getUserInfo() != null) return false;
            String h = u.getHost().toLowerCase(Locale.ROOT);
            return PUSH_HOSTS.stream().anyMatch(a -> h.equals(a) || h.endsWith("." + a));
        } catch (Exception e) { return false; }
    }

    @Transactional
    public PushSubscription subscribe(Student s, String endpoint, String p256dh, String auth, String userAgent) {
        if (!enabled) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Push notifications are turned off on this server");
        if (endpoint == null || endpoint.length() > 700 || !allowedEndpoint(endpoint))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "This browser's push service is not supported");
        try {
            WebPush.publicFromRaw(WebPush.unb64(p256dh));
            if (WebPush.unb64(auth).length != 16) throw new IllegalArgumentException();
        } catch (Exception e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid subscription keys");
        }
        PushSubscription p = subs.findByEndpoint(endpoint).orElseGet(PushSubscription::new);
        p.setStudentId(s.getId());
        p.setEndpoint(endpoint);
        p.setP256dh(p256dh);
        p.setAuth(auth);
        p.setUserAgent(userAgent == null ? null : userAgent.length() > 300 ? userAgent.substring(0, 300) : userAgent);
        p.setFailures(0);
        subs.save(p);
        List<PushSubscription> mine = new ArrayList<>(subs.findByStudentId(s.getId()));
        if (mine.size() > 10) {
            mine.sort(Comparator.comparing(PushSubscription::getCreatedAt));
            subs.deleteAll(mine.subList(0, mine.size() - 10));
        }
        return p;
    }

    @Transactional
    public void unsubscribe(Student s, String endpoint) {
        subs.findByEndpoint(endpoint == null ? "" : endpoint).filter(p -> s.getId().equals(p.getStudentId())).ifPresent(subs::delete);
    }

    public int devices(Student s) { return subs.findByStudentId(s.getId()).size(); }

    // ------------------------------------------------------------------ sending

    /** Queues a push to every device of the student. Never blocks the caller. */
    public void sendLater(Long studentId, String title, String body, String url) {
        if (!enabled) return;
        pool.submit(() -> sendNow(studentId, title, body, url));
    }

    /** Sends right away; returns how many devices accepted it. */
    public int sendNow(Long studentId, String title, String body, String url) {
        if (!enabled) return 0;
        loadKeys();
        int ok = 0;
        byte[] payload;
        try {
            Map<String, String> m = new LinkedHashMap<>();
            m.put("title", clip(title, 120));
            m.put("body", clip(body, 300));
            m.put("url", url == null || !url.startsWith("/") ? "/" : url);
            payload = json.writeValueAsBytes(m);
        } catch (Exception e) { return 0; }
        for (PushSubscription p : subs.findByStudentId(studentId)) {
            try {
                byte[] encrypted = WebPush.encrypt(payload, WebPush.unb64(p.getP256dh()), WebPush.unb64(p.getAuth()));
                Map<String, String> h = new LinkedHashMap<>();
                h.put("Content-Encoding", "aes128gcm");
                h.put("Content-Type", "application/octet-stream");
                h.put("TTL", "86400");
                h.put("Urgency", "normal");
                h.put("Authorization", WebPush.vapidHeader(p.getEndpoint(), subject, vapidPrivate, vapidPublic, System.currentTimeMillis() / 1000));
                int status = transport.post(p.getEndpoint(), h, encrypted);
                if (status >= 200 && status < 300) {
                    p.setLastSuccessAt(LocalDateTime.now());
                    p.setFailures(0);
                    subs.save(p);
                    ok++;
                } else if (status == 404 || status == 410) {
                    subs.delete(p);   // the browser unsubscribed or the app was uninstalled
                } else {
                    fail(p, "HTTP " + status);
                }
            } catch (Exception e) {
                fail(p, e.getMessage());
            }
        }
        return ok;
    }

    private void fail(PushSubscription p, String why) {
        p.setFailures(p.getFailures() + 1);
        if (p.getFailures() >= 5) subs.delete(p); else subs.save(p);
        log.debug("Push to subscription #{} failed: {}", p.getId(), why);
    }

    private static String clip(String s, int n) { return s == null ? "" : s.length() > n ? s.substring(0, n - 1) + "…" : s; }
}
