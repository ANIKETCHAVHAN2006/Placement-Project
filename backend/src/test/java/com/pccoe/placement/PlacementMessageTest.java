package com.pccoe.placement;

import com.pccoe.placement.importing.ExtractedNotice;
import com.pccoe.placement.importing.MessageSplitter;
import com.pccoe.placement.importing.RuleBasedNoticeExtractor;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Real placement-cell message format (WhatsApp / email), with fictional companies and students. */
class PlacementMessageTest {
    private static final LocalDateTime AT = LocalDateTime.of(2026, 9, 3, 18, 0);

    private List<MessageSplitter.Message> messages() throws Exception {
        try (InputStream in = getClass().getResourceAsStream("/sample-placement-messages.txt")) {
            return MessageSplitter.split(new String(in.readAllBytes(), StandardCharsets.UTF_8));
        }
    }

    private ExtractedNotice extract(int i) throws Exception {
        return new RuleBasedNoticeExtractor().extract(null, messages().get(i).text(), AT).notice();
    }

    @Test
    void splitsNumberedAndUnnumberedMessages() throws Exception {
        assertEquals(6, messages().size());
    }

    @Test
    void newDriveWithSalaryRange() throws Exception {
        ExtractedNotice n = extract(0);
        assertEquals("NEW_DRIVE", n.category);
        assertEquals("Kestrel Gears Pvt Ltd", n.companyName);
        assertEquals("Technical Sales Engineer", n.role);
        assertEquals(3.5, n.packageLpa);
        assertEquals(5.5, n.packageMaxLpa);
        assertEquals(List.of("Electronics & Telecommunication", "Mechanical Engineering"), n.departments);
        assertEquals(List.of(2026, 2027), n.passoutYears);
        assertTrue(n.colleges.isEmpty(), "greeting and venue must not restrict colleges");
        assertEquals(LocalDateTime.of(2026, 9, 7, 10, 0), n.driveDate);
        assertEquals("Chakan, Pune", n.location);
    }

    @Test
    void reminderWithBondAndUnplacedRule() throws Exception {
        ExtractedNotice n = extract(1);
        assertEquals("Orbitron Software Ltd", n.companyName);
        assertTrue(n.updateHint);
        assertTrue(n.unplacedOnly);
        assertNotNull(n.bondDetails);
        assertEquals(LocalDateTime.of(2026, 9, 4, 11, 0), n.registrationDeadline);
        assertEquals("https://forms.gle/exampleOrbitron", n.applicationLink);
    }

    @Test
    void selectionListWithNames() throws Exception {
        ExtractedNotice n = extract(2);
        assertEquals("SELECTION", n.category);
        assertEquals("Kestrel Gears Pvt Ltd", n.companyName);
        assertEquals(20000, n.stipendPerMonth);
        assertEquals(List.of("Aarav Kulkarni", "Ananya Deshmukh", "Rohan Testcase Patil"), n.people.stream().map(p -> p.name).toList());
    }

    @Test
    void internshipWithPpo() throws Exception {
        ExtractedNotice n = extract(3);
        assertEquals("NEW_DRIVE", n.category);
        assertEquals("INTERNSHIP_PPO", n.jobType);
        assertEquals(40000, n.stipendPerMonth);
        assertEquals(12.0, n.ppoPackageLpa);
        assertNull(n.packageLpa, "PPO package must not be read as the internship package");
        assertEquals(6, n.durationMonths);
        assertEquals(3, n.vacancies);
        assertEquals(LocalDateTime.of(2026, 9, 8, 11, 0), n.registrationDeadline);
    }

    @Test
    void volunteerCall() throws Exception {
        assertEquals("VOLUNTEER", extract(4).category);
    }
}
