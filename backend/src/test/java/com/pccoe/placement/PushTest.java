package com.pccoe.placement;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pccoe.placement.model.Enums;
import com.pccoe.placement.model.NotificationPreference;
import com.pccoe.placement.model.Student;
import com.pccoe.placement.notify.PushService;
import com.pccoe.placement.notify.WebPush;
import com.pccoe.placement.repo.PushSubscriptionRepository;
import com.pccoe.placement.repo.StudentRepository;
import com.pccoe.placement.service.NotificationService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.Signature;
import java.security.interfaces.ECPublicKey;
import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.*;

/** Step 7: Web Push encryption/VAPID are standard-correct, subscriptions are restricted, preferences are honoured. */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:pushtest;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "app.storage.documents-dir=target/pushtest-storage/docs",
        "app.storage.logos-dir=target/pushtest-storage/logos",
        "app.email-import.enabled=false"
})
class PushTest {
    @Autowired PushService push;
    @Autowired PushSubscriptionRepository subs;
    @Autowired StudentRepository students;
    @Autowired NotificationService notifications;
    final ObjectMapper json = new ObjectMapper();

    record Sent(String endpoint, Map<String, String> headers, byte[] body) {}

    @Test
    void encryptionRoundTripAndVapidSignature() throws Exception {
        KeyPair ua = WebPush.newKeyPair();
        byte[] uaPub = WebPush.raw((ECPublicKey) ua.getPublic());
        byte[] auth = new byte[16];
        new Random(1).nextBytes(auth);
        byte[] body = WebPush.encrypt("hello placement".getBytes(StandardCharsets.UTF_8), uaPub, auth);
        assertEquals(4096, java.nio.ByteBuffer.wrap(body, 16, 4).getInt(), "record size in header");
        assertEquals("hello placement", new String(WebPush.decrypt(body, ua.getPrivate(), uaPub, auth), StandardCharsets.UTF_8));

        KeyPair vapid = WebPush.newKeyPair();
        byte[] vapidPub = WebPush.raw((ECPublicKey) vapid.getPublic());
        String header = WebPush.vapidHeader("https://fcm.googleapis.com/fcm/send/abc", "mailto:tpo@pccoepune.org", vapid.getPrivate(), vapidPub, 1_800_000_000L);
        String jwt = header.substring("vapid t=".length(), header.indexOf(", k="));
        String[] parts = jwt.split("\\.");
        JsonNode claims = json.readTree(WebPush.unb64(parts[1]));
        assertEquals("https://fcm.googleapis.com", claims.get("aud").asText());
        byte[] raw = WebPush.unb64(parts[2]);
        assertEquals(64, raw.length);
        // re-encode R||S as DER and verify with the public key
        java.lang.reflect.Method toDer = WebPush.class.getDeclaredMethod("rawToDer", byte[].class);
        toDer.setAccessible(true);
        Signature v = Signature.getInstance("SHA256withECDSA");
        v.initVerify(vapid.getPublic());
        v.update((parts[0] + "." + parts[1]).getBytes(StandardCharsets.US_ASCII));
        assertTrue(v.verify((byte[]) toDer.invoke(null, raw)));
    }

    @Test
    void subscriptionsSendingAndPreferences() throws Exception {
        Student s = students.findByPrnIgnoreCase("23ME1001").orElseThrow();
        KeyPair ua = WebPush.newKeyPair();
        String p256dh = WebPush.b64(WebPush.raw((ECPublicKey) ua.getPublic()));
        byte[] authBytes = new byte[16];
        String auth = WebPush.b64(authBytes);

        // Only real push services: no server-side requests to arbitrary addresses
        assertThrows(ResponseStatusException.class, () -> push.subscribe(s, "https://evil.example.com/x", p256dh, auth, null));
        assertThrows(ResponseStatusException.class, () -> push.subscribe(s, "http://fcm.googleapis.com/fcm/send/x", p256dh, auth, null));
        assertThrows(ResponseStatusException.class, () -> push.subscribe(s, "https://fcm.googleapis.com.evil.com/x", p256dh, auth, null));
        assertThrows(ResponseStatusException.class, () -> push.subscribe(s, "https://fcm.googleapis.com/fcm/send/x", "bad", auth, null));
        push.subscribe(s, "https://fcm.googleapis.com/fcm/send/device-1", p256dh, auth, "test");
        push.subscribe(s, "https://web.push.apple.com/device-2", p256dh, auth, "test");
        assertEquals(2, push.devices(s));

        List<Sent> sent = new CopyOnWriteArrayList<>();
        push.setTransport((endpoint, headers, body) -> { sent.add(new Sent(endpoint, headers, body)); return endpoint.contains("apple") ? 410 : 201; });
        assertEquals(1, push.sendNow(s.getId(), "Offer from CloudPeak", "Accept by Friday", "/offers"));
        assertEquals(1, push.devices(s), "the 410 Gone subscription is removed");
        Sent fcm = sent.stream().filter(x -> x.endpoint().contains("fcm")).findFirst().orElseThrow();
        assertEquals("aes128gcm", fcm.headers().get("Content-Encoding"));
        assertTrue(fcm.headers().get("Authorization").startsWith("vapid t="));
        JsonNode msg = json.readTree(WebPush.decrypt(fcm.body(), ua.getPrivate(), WebPush.unb64(p256dh), authBytes));
        assertEquals("Offer from CloudPeak", msg.get("title").asText());
        assertEquals("/offers", msg.get("url").asText());

        // Muting new drives stops pushes for them, but offers always go out
        NotificationPreference pref = new NotificationPreference();
        pref.setEmailEnabled(false);
        pref.setPushEnabled(true);
        pref.setMuted(List.of("NEW_DRIVES", "OFFERS"));
        NotificationPreference saved = notifications.savePreferences(s, pref);
        assertEquals(List.of("NEW_DRIVES"), saved.getMuted(), "offers can't be muted");
        sent.clear();
        notifications.notify(s, Enums.NotificationType.NEW_OPPORTUNITY, "New drive", "x", "/opportunities");
        notifications.notify(s, Enums.NotificationType.OFFER, "Offer", "y", "/offers");
        Thread.sleep(1500);
        assertEquals(1, sent.size(), "only the offer was pushed");
    }
}
