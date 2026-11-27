package com.pccoe.placement;

import com.icegreen.greenmail.junit5.GreenMailExtension;
import com.icegreen.greenmail.util.ServerSetupTest;
import com.pccoe.placement.model.*;
import com.pccoe.placement.repo.*;
import com.pccoe.placement.service.WeeklyReportService;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/** Change 11: the Monday report for heads of department. */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:weeklyreport;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "app.storage.documents-dir=target/weeklyreport-storage/docs",
        "app.storage.logos-dir=target/weeklyreport-storage/logos",
        "app.email-import.enabled=false",
        "spring.mail.host=127.0.0.1", "spring.mail.port=3025",
        "app.reports.weekly-enabled=false"
})
class WeeklyReportTest {
    @RegisterExtension
    static GreenMailExtension smtp = new GreenMailExtension(ServerSetupTest.SMTP);

    @Autowired WeeklyReportService reports;
    @Autowired HodContactRepository contacts;
    @Autowired UserRepository users;
    @Autowired StudentRepository students;

    @Test
    @SuppressWarnings("unchecked")
    void reportContentsAndSending() throws Exception {
        User admin = users.findByUsernameIgnoreCase("admin").orElseThrow();
        LocalDate monday = LocalDate.now().with(java.time.temporal.TemporalAdjusters.nextOrSame(java.time.DayOfWeek.MONDAY));
        LocalDate week = WeeklyReportService.weekStart(monday);
        assertEquals(monday.minusWeeks(1), week);

        Map<String, Object> d = reports.data("Mechanical Engineering", null, week);
        Map<String, Object> st = (Map<String, Object>) d.get("standing");
        long mechBatch = students.findByDepartmentIgnoreCase("Mechanical Engineering").stream().filter(s -> Objects.equals(s.getPassoutYear(), d.get("batch"))).count();
        assertEquals(mechBatch, ((Number) st.get("students")).longValue());
        assertFalse(((List<?>) d.get("upcoming")).isEmpty(), "Mechanical drives close in the next two weeks");
        String html = reports.html(d);
        assertTrue(html.contains("Weekly placement report: Mechanical Engineering"));
        assertTrue(html.contains("Eligible but not registering"));
        // a college-limited view only counts that college
        Map<String, Object> nm = reports.data("Mechanical Engineering", "NMIET", week);
        assertTrue(((Number) ((Map<String, Object>) nm.get("standing")).get("students")).longValue() < mechBatch);

        // student names are escaped in the HTML
        Student s = students.findByPrnIgnoreCase("23ME1001").orElseThrow();
        String old = s.getName();
        s.setName("<script>x</script>");
        students.save(s);
        assertFalse(reports.preview("Mechanical Engineering", null).contains("<script>x"));
        s.setName(old);
        students.save(s);

        // only college addresses
        assertThrows(ResponseStatusException.class, () -> reports.saveContact(null, new WeeklyReportService.ContactInput("Mechanical Engineering", null, "X", "hod@gmail.com", true), admin));

        // Monday job: one email per active contact, never twice for the same week
        int active = contacts.findByActiveTrue().size();
        assertEquals(3, active);
        assertEquals(active, reports.runWeekly(monday));
        assertEquals(0, reports.runWeekly(monday), "a restart on Monday doesn't send again");
        MimeMessage[] got = smtp.getReceivedMessages();
        assertEquals(active, got.length);
        MimeMessage mech = Arrays.stream(got).filter(m -> { try { return m.getAllRecipients()[0].toString().equals("hod.mech@pccoepune.org"); } catch (Exception e) { return false; } }).findFirst().orElseThrow();
        assertTrue(mech.getSubject().startsWith("Weekly placement report: Mechanical Engineering"));

        // Send now works any time and is logged as manual
        HodContact c = contacts.findAllByOrderByDepartmentAscNameAsc().get(0);
        assertTrue(reports.sendNow(c.getId(), admin).isOk());
        assertEquals(active + 1, smtp.getReceivedMessages().length);
    }
}
