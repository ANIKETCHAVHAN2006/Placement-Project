package com.pccoe.placement;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.icegreen.greenmail.junit5.GreenMailExtension;
import com.icegreen.greenmail.util.GreenMailUtil;
import com.icegreen.greenmail.util.ServerSetupTest;
import com.pccoe.placement.importing.MailboxService;
import com.pccoe.placement.repo.ImportedNoticeRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Full application with an in-memory database: college-email login flow and IMAP inbox sync against a local mail server. */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:itest;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "app.storage.documents-dir=target/itest-storage/docs",
        "app.storage.logos-dir=target/itest-storage/logos",
        "app.auth.dev-show-code=true"
})
@AutoConfigureMockMvc
class IntegrationTest {
    @RegisterExtension
    static GreenMailExtension mail = new GreenMailExtension(ServerSetupTest.SMTP_IMAP)
            .withConfiguration(com.icegreen.greenmail.configuration.GreenMailConfiguration.aConfig().withUser("tpo@pccoepune.org", "app-pass-1234"));

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired MailboxService mailbox;
    @Autowired ImportedNoticeRepository imports;

    private JsonNode post(String url, Object body, int expect, String token) throws Exception {
        var req = org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(url).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
        if (token != null) req.header("Authorization", "Bearer " + token);
        String res = mvc.perform(req).andExpect(status().is(expect)).andReturn().getResponse().getContentAsString();
        return res.isBlank() ? null : json.readTree(res);
    }

    @Test
    void studentMustVerifyCollegeEmail() throws Exception {
        // ERP password correct, but no verified college email yet -> no access token, only a verification step
        JsonNode step = post("/api/auth/student-login", java.util.Map.of("prn", "23CE1001", "password", "student123"), 200, null);
        assertTrue(step.get("verificationRequired").asBoolean());
        assertNull(step.get("token"));
        String vt = step.get("verificationToken").asText();

        // The verification token is not a login token
        mvc.perform(get("/api/student/dashboard").header("Authorization", "Bearer " + vt)).andExpect(status().isUnauthorized());

        // Only college addresses are accepted
        post("/api/auth/email/send-code", java.util.Map.of("verificationToken", vt, "email", "someone@gmail.com"), 400, null);

        JsonNode sent = post("/api/auth/email/send-code", java.util.Map.of("verificationToken", vt, "email", "ananya.d23@pccoepune.org"), 200, null);
        String code = sent.get("devCode").asText();
        assertEquals(6, code.length());

        // Rate limit: a second code within a minute is refused
        post("/api/auth/email/send-code", java.util.Map.of("verificationToken", vt, "email", "ananya.d23@pccoepune.org"), 429, null);

        String wrong = code.equals("000000") ? "111111" : "000000";
        post("/api/auth/email/verify", java.util.Map.of("verificationToken", vt, "email", "ananya.d23@pccoepune.org", "code", wrong), 400, null);
        var res = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/auth/email/verify")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(java.util.Map.of("verificationToken", vt, "email", "ananya.d23@pccoepune.org", "code", code))))
                .andExpect(status().isOk()).andReturn().getResponse();
        JsonNode ok = json.readTree(res.getContentAsString());
        assertNull(ok.get("token"), "the session token must not be readable by page scripts");
        jakarta.servlet.http.Cookie cookie = res.getCookie("PH_SESSION");
        assertNotNull(cookie);
        assertTrue(cookie.isHttpOnly());
        assertEquals("ananya.d23@pccoepune.org", ok.get("user").get("student").get("collegeEmail").asText());
        mvc.perform(get("/api/student/dashboard").cookie(cookie)).andExpect(status().isOk());

        // Next login goes straight in (session cookie, no extra step)
        var again = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/auth/student-login")
                .contentType(MediaType.APPLICATION_JSON).content("{\"prn\":\"23CE1001\",\"password\":\"student123\"}"))
                .andExpect(status().isOk()).andReturn().getResponse();
        assertNotNull(again.getCookie("PH_SESSION"));
    }

    @Test
    void inboxSyncImportsOnlyNewPlacementEmailsFromAllowedSenders() throws Exception {
        GreenMailUtil.sendTextEmail("tpo@pccoepune.org", "dean.placement@pccoepune.org",
                "Zenith Motors Recruitment Drive for BE/BTech (Mechanical) 2027 Batch || CTC: 4.2 LPA",
                "Greetings from CENTRAL PLACEMENT CELL !!\n\nName of the Company: Zenith Motors\nRole: Graduate Engineer Trainee\n"
                        + "Eligible Batch: 2027\nSalary : 4.2 LPA\nLast date to register: 20-11-2026 till 11:00 AM\n\nBest Regards,\nDean", ServerSetupTest.SMTP);
        GreenMailUtil.sendTextEmail("tpo@pccoepune.org", "offers@shopping.example.com", "Big sale this weekend",
                "50% off on shoes", ServerSetupTest.SMTP);
        GreenMailUtil.sendTextEmail("tpo@pccoepune.org", "friend@gmail.com", "Placement drive gossip",
                "did you register for the drive? lpa is good", ServerSetupTest.SMTP);

        mailbox.save(new MailboxService.Config(false, "127.0.0.1", ServerSetupTest.IMAP.getPort(), false,
                "tpo@pccoepune.org", "app-pass-1234", "INBOX", "pccoepune.org", LocalDate.now().minusDays(2).toString(), 10, true));
        assertTrue((Boolean) mailbox.test().get("ok"));

        long before = imports.count();
        MailboxService.SyncResult r = mailbox.sync();
        assertNull(r.error());
        assertEquals(3, r.scanned());
        assertEquals(1, r.imported(), "only the placement email from the allowed domain");
        assertEquals(before + 1, imports.count());
        var n = imports.findAllByOrderByReceivedAtDesc().stream().filter(x -> x.getSubject() != null && x.getSubject().contains("Zenith")).findFirst().orElseThrow();
        assertEquals("NEW_DRIVE", n.getCategory());
        assertTrue(n.getExtractedJson().contains("Zenith Motors"));

        // Mails are left unread on the server
        var msgs = mail.getReceivedMessages();
        for (var m : msgs) assertFalse(m.isSet(jakarta.mail.Flags.Flag.SEEN));

        // Second run: nothing new
        MailboxService.SyncResult again = mailbox.sync();
        assertEquals(0, again.scanned());
        assertEquals(0, again.imported());

        // A new email arrives -> only that one is read
        GreenMailUtil.sendTextEmail("tpo@pccoepune.org", "dean.placement@pccoepune.org",
                "Reminder : Zenith Motors Recruitment Drive for BE/BTech (Mechanical) 2027 Batch",
                "Greetings from CENTRAL PLACEMENT CELL !!\nLast date to register: 20-11-2026 till 11:00 AM\nRegistration Link : https://forms.gle/x\n\nBest Regards,\nDean", ServerSetupTest.SMTP);
        MailboxService.SyncResult third = mailbox.sync();
        assertEquals(1, third.scanned());
        assertEquals(1, third.imported());

        // Wrong password is reported clearly
        mailbox.save(new MailboxService.Config(false, "127.0.0.1", ServerSetupTest.IMAP.getPort(), false,
                "tpo@pccoepune.org", "wrong", "INBOX", "", null, 10, true));
        assertNotNull(mailbox.sync().error());
    }
}
