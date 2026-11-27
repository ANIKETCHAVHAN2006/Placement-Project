package com.pccoe.placement;

import com.icegreen.greenmail.junit5.GreenMailExtension;
import com.icegreen.greenmail.util.ServerSetupTest;
import com.pccoe.placement.model.*;
import com.pccoe.placement.repo.*;
import com.pccoe.placement.service.MailBudget;
import com.pccoe.placement.service.NotificationService;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.time.*;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Daily summary emails and the email budget, against a local SMTP server. */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:digesttest;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "app.storage.documents-dir=target/digesttest-storage/docs",
        "app.storage.logos-dir=target/digesttest-storage/logos",
        "app.seed.enabled=false",
        "spring.mail.host=127.0.0.1", "spring.mail.port=3025",
        "app.mail.daily-limit=40", "app.mail.digest-time=07:30"
})
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class EmailDigestTest {
    @RegisterExtension
    static GreenMailExtension smtp = new GreenMailExtension(ServerSetupTest.SMTP);

    @Autowired NotificationService notifications;
    @Autowired StudentRepository students;
    @Autowired NotificationRepository repo;
    @Autowired MailBudget budget;

    private Student student(String name, boolean digest) {
        Student s = new Student();
        s.setPrn("27DG" + System.nanoTime() % 1_000_000);
        s.setName(name);
        s.setEmail(name.toLowerCase().replace(' ', '.') + "@pccoepune.org");
        s.setCollege("PCCOE"); s.setDepartment("Computer Engineering"); s.setCourse("B.E./B.Tech");
        s.setPassoutYear(2027); s.setCurrentYear(4); s.setCgpa(8.0); s.setPercentage(80.0);
        s = students.save(s);
        NotificationPreference p = notifications.preferences(s);
        p.setEmailDigest(digest);
        notifications.savePreferences(s, p);
        return s;
    }

    private List<MimeMessage> mailTo(Student s, int expected) throws Exception {
        long end = System.currentTimeMillis() + 3000;
        List<MimeMessage> l;
        do {
            l = Arrays.stream(smtp.getReceivedMessages()).filter(m -> {
                try { return m.getAllRecipients()[0].toString().equals(s.getEmail()); } catch (Exception e) { return false; }
            }).toList();
            if (l.size() >= expected) break;
            Thread.sleep(100);
        } while (System.currentTimeMillis() < end);
        Thread.sleep(expected == 0 ? 500 : 0);   // when expecting none, give async senders time to (wrongly) send
        return Arrays.stream(smtp.getReceivedMessages()).filter(m -> {
            try { return m.getAllRecipients()[0].toString().equals(s.getEmail()); } catch (Exception e) { return false; }
        }).toList();
    }

    @Test @Order(1)
    void summaryByDefaultButUrgentAtOnce() throws Exception {
        Student s = student("Digest Default", true);
        assertTrue(notifications.preferences(s).isEmailDigest());
        Notification drive = notifications.notify(s, Enums.NotificationType.NEW_OPPORTUNITY, "New drive: Acme", "Acme is hiring.", "/opportunities/1");
        notifications.notify(s, Enums.NotificationType.ANNOUNCEMENT, "Seminar on Friday", "Hall A, 3 pm", "/notifications");
        assertEquals("DIGEST", repo.findById(drive.getId()).orElseThrow().getEmailState());
        assertEquals(0, mailTo(s, 0).size(), "non-urgent alerts wait for the summary");

        notifications.notify(s, Enums.NotificationType.OFFER, "Offer from Acme", "Accept by Friday", "/offers");
        var now = mailTo(s, 1);
        assertEquals(1, now.size(), "offers are emailed straight away");
        assertTrue(now.get(0).getSubject().contains("Offer from Acme"));

        assertEquals(1, notifications.sendDigestsDue(LocalDateTime.now()));
        var all = mailTo(s, 2);
        assertEquals(2, all.size());
        MimeMessage summary = all.stream().filter(m -> { try { return m.getSubject().contains("daily summary"); } catch (Exception e) { return false; } }).findFirst().orElseThrow();
        assertEquals("[Placement Cell] Your daily summary: 2 updates", summary.getSubject());
        String body = summary.getContent().toString();
        assertTrue(body.contains("New drives and internships") && body.contains("New drive: Acme") && body.contains("Seminar on Friday"), body);
        assertEquals("DIGESTED", repo.findById(drive.getId()).orElseThrow().getEmailState());
        assertEquals(0, notifications.sendDigestsDue(LocalDateTime.now()), "each item is summarised only once");
    }

    @Test @Order(2)
    void instantWhenTheStudentChoosesIt() throws Exception {
        Student s = student("Instant Student", false);
        Notification n = notifications.notify(s, Enums.NotificationType.NEW_OPPORTUNITY, "New drive: Beta", "Beta is hiring.", "/opportunities/2");
        assertEquals(1, mailTo(s, 1).size());
        assertNull(repo.findById(n.getId()).orElseThrow().getEmailState());
    }

    @Test @Order(3)
    void summaryOnlyIncludesWhatWasWaitingAtSummaryTime() {
        // At 06:00 the last summary moment is yesterday 07:30; at 09:00 it is today 07:30.
        ZonedDateTime early = ZonedDateTime.of(2026, 11, 16, 6, 0, 0, 0, ZoneId.of("Asia/Kolkata"));
        ZonedDateTime late = early.withHour(9);
        ZonedDateTime y = ZonedDateTime.of(2026, 11, 15, 7, 30, 0, 0, ZoneId.of("Asia/Kolkata"));
        ZonedDateTime t = y.plusDays(1);
        assertEquals(y.withZoneSameInstant(ZoneId.systemDefault()).toLocalDateTime(), lastMoment(early));
        assertEquals(t.withZoneSameInstant(ZoneId.systemDefault()).toLocalDateTime(), lastMoment(late));
    }

    private LocalDateTime lastMoment(ZonedDateTime z) {
        try {
            var m = NotificationService.class.getDeclaredMethod("lastDigestMoment", ZonedDateTime.class);
            m.setAccessible(true);
            return (LocalDateTime) m.invoke(notifications, z);
        } catch (Exception e) { throw new RuntimeException(e); }
    }

    @Test @Order(4)
    void overBudgetInstantAlertsMoveToTheSummaryAndCodesStillGo() throws Exception {
        // Limit 40: instant alerts stop at 28, summaries at 34, urgent at 38, codes never.
        while (budget.usedLast24h() < 28) budget.recordCode();
        Student s = student("Over Budget", false);
        Notification n = notifications.notify(s, Enums.NotificationType.NEW_OPPORTUNITY, "New drive: Gamma", "Gamma is hiring.", "/opportunities/3");
        assertEquals(0, mailTo(s, 0).size(), "no instant email once 70% is used");
        assertEquals("DIGEST", repo.findById(n.getId()).orElseThrow().getEmailState(), "it waits for the summary instead");

        notifications.notify(s, Enums.NotificationType.SHORTLISTED, "Shortlisted: Gamma", "Interview tomorrow", "/applications");
        assertEquals(1, mailTo(s, 1).size(), "urgent mail still goes out below 95%");

        while (budget.usedLast24h() < 40) budget.recordCode();
        assertTrue(budget.tryReserve(MailBudget.Kind.CODE), "login codes are never refused");
        assertFalse(budget.tryReserve(MailBudget.Kind.URGENT));
        assertEquals(0, notifications.sendDigestsDue(LocalDateTime.now()), "summaries pause when the budget is used up");
        assertEquals("DIGEST", repo.findById(n.getId()).orElseThrow().getEmailState(), "and stay queued for later");
    }
}
