package com.pccoe.placement;

import com.pccoe.placement.model.*;
import com.pccoe.placement.notify.WhatsAppSender;
import com.pccoe.placement.repo.*;
import com.pccoe.placement.service.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/** Step 10c-f: match score, alumni referrals, DPDP export/erasure, WhatsApp message format. */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:s10test;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "app.storage.documents-dir=target/s10test-storage/docs",
        "app.storage.logos-dir=target/s10test-storage/logos",
        "app.email-import.enabled=false"
})
class Step10Test {
    @Autowired MatchService match;
    @Autowired AlumniService alumni;
    @Autowired PrivacyService privacy;
    @Autowired StudentRepository students;
    @Autowired OpportunityRepository opportunities;
    @Autowired UserRepository users;
    @Autowired DocumentRepository documents;
    @Autowired PlacementRepository placements;
    @Autowired StudentProfileRepository profiles;

    @Test
    void skillExtractionIsPrecise() throws Exception {
        var m = MatchService.class.getDeclaredMethod("extract", String.class);
        m.setAccessible(true);
        @SuppressWarnings("unchecked") Set<String> got = (Set<String>) m.invoke(null, "Java, Spring Boot, SQL joins and HTML/CSS. Summer internship in spring 2026. Good communication.");
        assertTrue(got.containsAll(List.of("Java", "Spring Boot", "SQL", "HTML", "CSS", "Communication")), got.toString());
        assertFalse(got.contains("JavaScript"), "Java must not match JavaScript");
        assertFalse(got.contains("Machine Learning"), "'ml' inside 'html' must not count");
    }

    @Test
    void matchAndSuggestions() {
        Student demo = students.findByPrnIgnoreCase("23ME1001").orElseThrow();   // has SolidWorks/ANSYS/GD&T in the seeded profile
        Opportunity design = opportunities.findAll().stream().filter(o -> o.getCompany().getName().startsWith("Deccan")).findFirst().orElseThrow();
        design.setDescription("Design of sheet-metal parts in SolidWorks with GD&T; FEA in ANSYS; knowledge of CATIA preferred.");
        opportunities.save(design);
        var mm = match.match(demo, design);
        assertTrue(mm.matched().containsAll(List.of("SolidWorks", "GD&T", "ANSYS")), mm.toString());
        assertTrue(mm.missing().contains("CATIA"));
        assertEquals(75, mm.percent());
        for (Map<String, Object> s : match.suggestions(demo, 10)) assertTrue(((MatchService.Match) s.get("match")).eligible());
    }

    @Test
    void referralsAndPrivacy() {
        Student alum = students.findAll().stream().filter(s -> Objects.equals(s.getPassoutYear(), 2026)).findFirst().orElseThrow();
        Student current = students.findByPrnIgnoreCase("23CE1001").orElseThrow();
        assertTrue(AlumniService.isAlumnus(alum));
        assertFalse(AlumniService.isAlumnus(current));
        assertThrows(ResponseStatusException.class, () -> alumni.post(current, new AlumniService.ReferralInput("X", "Y", null, "desc", null, null, false)));
        assertThrows(ResponseStatusException.class, () -> alumni.post(alum, new AlumniService.ReferralInput("BluePeak FinTech", "SDE", "Mumbai", "Backend team hiring", "javascript:x", null, true)));
        Referral r = alumni.post(alum, new AlumniService.ReferralInput("BluePeak FinTech", "SDE", "Mumbai", "Backend team hiring", "https://jobs.example.com/1", LocalDate.now().plusDays(5), true));
        assertEquals("PENDING", r.getStatus());
        assertThrows(ResponseStatusException.class, () -> alumni.requestReferral(current, r.getId(), "hi", false), "not visible until approved");
        alumni.review(r.getId(), true, null, "admin");
        ReferralInterest i = alumni.requestReferral(current, r.getId(), "Interested!", true);
        assertTrue(i.isResumeShared());
        assertNotNull(alumni.sharedResume(alum, i.getId()));
        assertThrows(ResponseStatusException.class, () -> alumni.sharedResume(current, i.getId()), "only the alumnus who posted can see shared resumes");
        assertThrows(ResponseStatusException.class, () -> alumni.requestReferral(current, r.getId(), "again", false));

        // DPDP: consent, export, erasure
        privacy.accept(current, false);
        assertEquals(true, privacy.status(current).get("accepted"));
        Map<String, Object> export = privacy.export(current);
        assertTrue(export.containsKey("applications") && export.containsKey("documents") && export.containsKey("referralRequests"));
        DataRequest req = privacy.requestErasure(current, "Leaving the college");
        assertThrows(ResponseStatusException.class, () -> privacy.requestErasure(current, "again"));
        assertThrows(ResponseStatusException.class, () -> privacy.handle(req.getId(), false, "", "admin"), "a refusal needs a reason");
        Long sid = current.getId();
        privacy.handle(req.getId(), true, "Done", "admin");
        Student erased = students.findById(sid).orElseThrow();
        assertEquals("Former student", erased.getName());
        assertNull(erased.getCollegeEmail());
        assertTrue(erased.getPrn().startsWith("ERASED-"));
        assertTrue(documents.findByStudentIdOrderByUploadedAtDesc(sid).isEmpty());
        assertTrue(profiles.findByStudentId(sid).isEmpty());
        assertTrue(users.findAll().stream().filter(u -> u.getStudent() != null && u.getStudent().getId().equals(sid)).noneMatch(User::isActive));
        assertTrue(users.findByUsernameIgnoreCase("23CE1001").isEmpty(), "the old login name is released");
    }

    @Test
    void whatsAppFormat() throws Exception {
        assertEquals("919876543210", WhatsAppSender.normalise("+91 98765 43210"));
        assertEquals("919876543210", WhatsAppSender.normalise("9876543210"));
        assertNull(WhatsAppSender.normalise("12345"));
        WhatsAppSender w = new WhatsAppSender(true, "123", "tok", "placement_update", "en", "v21.0");
        List<String> sent = new ArrayList<>();
        w.setTransport((url, token, json) -> { sent.add(url + " " + json); return 200; });
        assertTrue(w.send("919876543210", "Offer from CloudPeak", "Accept by Friday"));
        assertTrue(sent.get(0).startsWith("https://graph.facebook.com/v21.0/123/messages"));
        assertTrue(sent.get(0).contains("\"type\":\"template\"") && sent.get(0).contains("\"name\":\"placement_update\""));
    }
}
