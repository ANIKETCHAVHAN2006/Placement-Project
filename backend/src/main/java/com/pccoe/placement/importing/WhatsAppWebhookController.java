package com.pccoe.placement.importing;

import com.fasterxml.jackson.databind.JsonNode;
import com.pccoe.placement.model.Enums;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;

/**
 * Phase 2: webhook for the official WhatsApp Business Cloud API (Meta). Messages sent to the college's
 * official placement number are queued for admin review - personal WhatsApp groups are NOT scraped.
 * Configure the webhook URL https://your-domain/api/integrations/whatsapp/webhook in the Meta app and set
 * app.whatsapp.enabled=true and app.whatsapp.verify-token. In production also verify the X-Hub-Signature-256 header.
 */
@RestController
@RequestMapping("/api/integrations/whatsapp/webhook")
public class WhatsAppWebhookController {
    private final ImportService imports;
    private final boolean enabled;
    private final String verifyToken;

    public WhatsAppWebhookController(ImportService imports,
                                     @Value("${app.whatsapp.enabled}") boolean enabled,
                                     @Value("${app.whatsapp.verify-token}") String verifyToken) {
        this.imports = imports;
        this.enabled = enabled;
        this.verifyToken = verifyToken;
    }

    /** Meta's subscription handshake. */
    @GetMapping
    public ResponseEntity<String> verify(@RequestParam(name = "hub.mode", required = false) String mode,
                                         @RequestParam(name = "hub.verify_token", required = false) String token,
                                         @RequestParam(name = "hub.challenge", required = false) String challenge) {
        if (enabled && "subscribe".equals(mode) && verifyToken.equals(token)) return ResponseEntity.ok(challenge);
        return ResponseEntity.status(403).build();
    }

    @PostMapping
    public ResponseEntity<Void> receive(@RequestBody JsonNode payload) {
        if (!enabled) return ResponseEntity.status(404).build();
        for (JsonNode entry : payload.path("entry")) {
            for (JsonNode change : entry.path("changes")) {
                // Only messages sent to the official placement number are processed; each one waits for admin review.
                for (JsonNode msg : change.path("value").path("messages")) {
                    String text = msg.path("text").path("body").asText(null);
                    if (text == null || text.isBlank()) continue;
                    long ts = msg.path("timestamp").asLong(Instant.now().getEpochSecond());
                    imports.ingest(Enums.ImportSource.WHATSAPP, null, msg.path("from").asText(null), text,
                            LocalDateTime.ofInstant(Instant.ofEpochSecond(ts), ZoneId.systemDefault()));
                }
            }
        }
        return ResponseEntity.ok().build();
    }
}
