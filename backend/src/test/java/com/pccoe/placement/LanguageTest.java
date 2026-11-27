package com.pccoe.placement;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.icegreen.greenmail.junit5.GreenMailExtension;
import com.icegreen.greenmail.util.ServerSetupTest;
import com.pccoe.placement.i18n.LocalizedText;
import com.pccoe.placement.i18n.Messages;
import com.pccoe.placement.i18n.Msg;
import com.pccoe.placement.model.Enums;
import com.pccoe.placement.model.Notification;
import com.pccoe.placement.repo.NotificationRepository;
import com.pccoe.placement.repo.StudentRepository;
import com.pccoe.placement.service.NotificationService;
import jakarta.mail.internet.MimeMessage;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Change 6: notifications, emails and the daily summary in the student's language (Marathi, Hindi). */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:langtest;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "app.storage.documents-dir=target/langtest-storage/docs",
        "app.storage.logos-dir=target/langtest-storage/logos",
        "app.email-import.enabled=false",
        "spring.mail.host=127.0.0.1", "spring.mail.port=3025"
})
@AutoConfigureMockMvc
class LanguageTest {
    @RegisterExtension
    static GreenMailExtension smtp = new GreenMailExtension(ServerSetupTest.SMTP);

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired NotificationService notifications;
    @Autowired NotificationRepository repo;
    @Autowired StudentRepository students;

    @Test
    void catalogueIsCompleteInEveryLanguage() {
        assertEquals(Set.of(), Messages.missing("mr"), "every message needs Marathi");
        assertEquals(Set.of(), Messages.missing("hi"), "every message needs Hindi");
        Msg offer = Msg.of("offer.issued.body", "role", "GET", "respondBy", "2026-12-02T17:00");
        assertTrue(Messages.render(offer, "en").contains("by 2 December, 5:00 pm"), Messages.render(offer, "en"));
        assertTrue(Messages.render(offer, "mr").contains("2 डिसेंबर"), Messages.render(offer, "mr"));
        assertTrue(Messages.render(offer, "hi").contains("2 दिसंबर"), Messages.render(offer, "hi"));
        assertEquals("Acme: शॉर्टलिस्ट", Messages.render(Msg.of("status.title", "company", "Acme", "status", "@status.SHORTLISTED"), "mr"));
        assertEquals("Acme: टेस्ट राउंड", Messages.render(Msg.of("status.title", "company", "Acme", "status", "@status.TEST"), "hi"));
        assertTrue(Messages.render(offer, "xx").startsWith("You have been selected"), "unknown language falls back to English");
    }

    private Cookie login(String prn) throws Exception {
        return Objects.requireNonNull(mvc.perform(post("/api/auth/student-login").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("prn", prn, "password", "student123")))).andReturn().getResponse().getCookie("PH_SESSION"));
    }

    private void setLanguage(Cookie c, String lang, int expect) throws Exception {
        mvc.perform(put("/api/student/language").cookie(c).header("X-Requested-With", "PlaceHub").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("language", lang)))).andExpect(status().is(expect));
    }

    private MimeMessage mailTo(String addr, String subjectPart) throws Exception {
        for (int i = 0; i < 40; i++) {
            for (MimeMessage m : smtp.getReceivedMessages())
                if (m.getAllRecipients()[0].toString().equals(addr) && m.getSubject().contains(subjectPart)) return m;
            Thread.sleep(100);
        }
        throw new AssertionError("no email to " + addr + " containing " + subjectPart);
    }

    @Test
    void marathiStudentGetsMarathiEmailAndListEnglishStaysStored() throws Exception {
        Cookie c = login("23ME1001");
        setLanguage(c, "mr", 200);
        setLanguage(c, "fr", 400);
        var s = students.findByPrnIgnoreCase("23ME1001").orElseThrow();
        assertEquals("mr", s.getLanguage());

        Notification n = notifications.notify(s, Enums.NotificationType.OFFER,
                LocalizedText.of(Msg.of("offer.issued.title", "company", "Deccan Design Labs"),
                        Msg.of("offer.issued.body", "role", "Design Engineer", "respondBy", "2026-12-02T17:00")), "/offers");
        assertEquals("Congratulations! Offer from Deccan Design Labs", repo.findById(n.getId()).orElseThrow().getTitle(), "stored in English for staff and exports");

        MimeMessage mail = mailTo(s.notificationEmail(), "Deccan Design Labs");
        assertEquals("[Placement Cell] अभिनंदन! Deccan Design Labs कडून ऑफर", mail.getSubject());
        String body = mail.getContent().toString();
        assertTrue(body.startsWith("नमस्कार " + s.getName()), body);
        assertTrue(body.contains("2 डिसेंबर") && body.contains("प्रशिक्षण व प्लेसमेंट विभाग"), body);

        String list = mvc.perform(get("/api/student/notifications").cookie(c)).andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        JsonNode first = json.readTree(list).get("items").get(0);
        assertEquals("अभिनंदन! Deccan Design Labs कडून ऑफर", first.get("title").asText());
        assertFalse(list.contains("i18n"), "internal form not exposed");

        // Staff-typed announcements stay as written.
        notifications.notify(s, Enums.NotificationType.ANNOUNCEMENT, "Seminar on Friday", "Hall A, 3 pm", "/notifications");
        String list2 = mvc.perform(get("/api/student/notifications").cookie(c)).andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        assertEquals("Seminar on Friday", json.readTree(list2).get("items").get(0).get("title").asText());
    }

    @Test
    void hindiDailySummary() throws Exception {
        var s = students.findAll().stream().filter(x -> x.isEmailVerified() && x.getLanguage() == null && x.getPassoutYear() == 2027).skip(3).findFirst().orElseThrow();
        s.setLanguage("hi");
        students.save(s);
        notifications.notify(s, Enums.NotificationType.NEW_OPPORTUNITY,
                LocalizedText.of(Msg.of("drive.new.title", "company", "Zentrix Labs"), Msg.of("seg.role", "role", "SDE"),
                        Msg.of("seg.package", "lpa", "12.0"), Msg.of("seg.registerBy", "deadline", "2026-12-05T23:59")), "/opportunities/1");
        notifications.sendDigestsDue(LocalDateTime.now().plusSeconds(1));
        MimeMessage d = mailTo(s.notificationEmail(), "दैनिक सारांश");
        String body = d.getContent().toString();
        assertTrue(body.startsWith("नमस्ते " + s.getName()), body);
        assertTrue(body.contains("नई ड्राइव और इंटर्नशिप") && body.contains("नया अवसर: Zentrix Labs") && body.contains("पैकेज 12.0 LPA।")
                && body.contains("5 दिसंबर"), body);
    }
}
