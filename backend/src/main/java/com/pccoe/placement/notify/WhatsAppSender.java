package com.pccoe.placement.notify;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Sends alerts from the college's official WhatsApp Business number (WhatsApp Cloud API, template messages).
 * Off until the placement cell sets the phone number ID, access token and an approved template. Only students
 * who switch on WhatsApp alerts get messages.
 */
@Service
public class WhatsAppSender {
    private static final Logger log = LoggerFactory.getLogger(WhatsAppSender.class);

    public interface Transport { int post(String url, String token, String json) throws Exception; }

    private final boolean enabled;
    private final String phoneNumberId;
    private final String token;
    private final String template;
    private final String language;
    private final String apiVersion;
    private final ObjectMapper json = new ObjectMapper();
    private final ExecutorService pool = Executors.newFixedThreadPool(2, r -> { Thread t = new Thread(r, "whatsapp"); t.setDaemon(true); return t; });
    private Transport transport;

    public WhatsAppSender(@Value("${app.whatsapp.send.enabled:false}") boolean enabled,
                          @Value("${app.whatsapp.send.phone-number-id:}") String phoneNumberId,
                          @Value("${app.whatsapp.send.access-token:}") String token,
                          @Value("${app.whatsapp.send.template:placement_update}") String template,
                          @Value("${app.whatsapp.send.language:en}") String language,
                          @Value("${app.whatsapp.send.api-version:v21.0}") String apiVersion) {
        this.enabled = enabled && !phoneNumberId.isBlank() && !token.isBlank();
        this.phoneNumberId = phoneNumberId;
        this.token = token;
        this.template = template;
        this.language = language;
        this.apiVersion = apiVersion;
        HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
        this.transport = (url, tok, body) -> http.send(HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(15))
                .header("Authorization", "Bearer " + tok).header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.discarding()).statusCode();
    }

    public boolean isEnabled() { return enabled; }
    public void setTransport(Transport t) { this.transport = t; }

    /** Indian mobile numbers to E.164 without "+": 9876543210 -> 919876543210. Returns null if it doesn't look valid. */
    public static String normalise(String mobile) {
        if (mobile == null) return null;
        String d = mobile.replaceAll("\\D", "");
        if (d.length() == 10 && d.matches("[6-9]\\d{9}")) return "91" + d;
        if (d.length() == 12 && d.startsWith("91") && d.substring(2).matches("[6-9]\\d{9}")) return d;
        return null;
    }

    /** Template with two body parameters: {{1}} title, {{2}} message. */
    String body(String to, String title, String message) throws Exception {
        Map<String, Object> tpl = new LinkedHashMap<>();
        tpl.put("name", template);
        tpl.put("language", Map.of("code", language));
        tpl.put("components", List.of(Map.of("type", "body", "parameters", List.of(
                Map.of("type", "text", "text", clip(title, 120)), Map.of("type", "text", "text", clip(message, 600))))));
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("messaging_product", "whatsapp");
        m.put("to", to);
        m.put("type", "template");
        m.put("template", tpl);
        return json.writeValueAsString(m);
    }

    public void sendLater(String mobile, String title, String message) {
        if (!enabled) return;
        String to = normalise(mobile);
        if (to == null) return;
        pool.submit(() -> send(to, title, message));
    }

    public boolean send(String to, String title, String message) {
        try {
            int status = transport.post("https://graph.facebook.com/" + apiVersion + "/" + phoneNumberId + "/messages", token, body(to, title, message));
            if (status >= 200 && status < 300) return true;
            log.warn("WhatsApp message to {}… failed: HTTP {}", to.substring(0, 4), status);
        } catch (Exception e) {
            log.warn("WhatsApp message failed: {}", e.getMessage());
        }
        return false;
    }

    private static String clip(String s, int n) { return s == null ? "" : s.length() > n ? s.substring(0, n - 1) + "…" : s; }
}
