package com.pccoe.placement;

import com.pccoe.placement.model.*;
import com.pccoe.placement.repo.*;
import com.pccoe.placement.service.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Step 3: offers with deadlines, Dream / Super Dream placement policy and the debarment list. */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:offertest;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "app.storage.documents-dir=target/offertest-storage/docs",
        "app.storage.logos-dir=target/offertest-storage/logos",
        "app.email-import.enabled=false"
})
class OfferPolicyTest {
    @Autowired StudentRepository students;
    @Autowired CompanyRepository companies;
    @Autowired OpportunityRepository opportunityRepo;
    @Autowired ApplicationRepository applicationRepo;
    @Autowired PlacementRepository placements;
    @Autowired OfferRepository offerRepo;
    @Autowired ApplicationService applications;
    @Autowired OfferService offers;
    @Autowired PolicyService policy;
    @Autowired DebarmentService debarments;
    @Autowired EligibilityService eligibility;

    private int seq = 0;

    private Opportunity drive(double lpa) {
        Opportunity o = new Opportunity();
        o.setCompany(companies.findAll().get(seq % 5));
        o.setRole("Policy Test Role " + (++seq));
        o.setPackageLpa(lpa);
        o.setJobType(Enums.JobType.FULL_TIME);
        o.setStatus(Enums.OpportunityStatus.PUBLISHED);
        o.setPublishedAt(LocalDateTime.now());
        o.setRegistrationDeadline(LocalDateTime.now().plusDays(5));
        return opportunityRepo.save(o);
    }

    /** A new student with no history, eligible for the test drives. */
    private Student freshStudent(int n) {
        Student s = new Student();
        s.setPrn("27TS" + System.nanoTime() % 1_000_000 + n);
        s.setName("Policy Student " + n);
        s.setCollege("PCCOE");
        s.setDepartment("Computer Engineering");
        s.setCourse("B.E./B.Tech");
        s.setPassoutYear(2027);
        s.setCurrentYear(4);
        s.setCgpa(8.0);
        s.setPercentage(80.0);
        return students.save(s);
    }

    private Offer select(Student s, Opportunity o) {
        Application a = applications.apply(s, o.getId(), null);
        applications.updateStatus(a.getId(), Enums.ApplicationStatus.SELECTED, null, null);
        return offerRepo.findFirstByApplicationId(a.getId()).orElseThrow();
    }

    private void giveResume(Student s) {
        // applying needs a resume; reuse the generated demo resume of another student is not allowed, so make one
        com.pccoe.placement.model.StudentDocument d = new com.pccoe.placement.model.StudentDocument();
        d.setStudent(s);
        d.setCategory(Enums.DocumentCategory.RESUME);
        d.setDocType("Resume");
        d.setLabel("Resume");
        d.setFileName("r.pdf");
        d.setContentType("application/pdf");
        d.setStorageKey("none");
        d.setDefaultResume(true);
        docs.save(d);
    }

    @Autowired DocumentRepository docs;

    @Test
    void tiersFollowThresholdsAndOverride() {
        assertEquals(Enums.OfferTier.REGULAR, policy.tierOf(5.0));
        assertEquals(Enums.OfferTier.DREAM, policy.tierOf(8.0));
        assertEquals(Enums.OfferTier.SUPER_DREAM, policy.tierOf(15.0));
        Opportunity o = new Opportunity();
        o.setPackageLpa(4.0);
        o.setTierOverride(Enums.OfferTier.DREAM);
        assertEquals(Enums.OfferTier.DREAM, policy.tierOf(o));
    }

    @Test
    void selectionCreatesOfferAndOnlyAcceptanceMakesAPlacement() {
        Student s = freshStudent(0);
        giveResume(s);
        Opportunity regular = drive(5.0), regular2 = drive(6.0), dream = drive(10.0), superDream = drive(18.0);

        Offer offer = select(s, regular);
        assertEquals(Enums.OfferStatus.PENDING, offer.getStatus());
        assertEquals(Enums.OfferTier.REGULAR, offer.getTier());
        assertNotNull(offer.getRespondBy());
        assertTrue(placements.findByStudent_IdOrderByCreatedAtDesc(s.getId()).isEmpty(), "no placement until the student accepts");

        // A pending offer doesn't block other drives
        assertTrue(eligibility.evaluate(s, regular2).eligible());

        offers.accept(s, offer.getId());
        assertEquals(1, placements.findByStudent_IdOrderByCreatedAtDesc(s.getId()).size());
        assertEquals(Enums.PlacementStatus.PLACED, students.findById(s.getId()).orElseThrow().getPlacementStatus());

        // Holding a Regular offer: other Regular drives are closed, Dream and Super Dream stay open
        var r = eligibility.evaluate(s, regular2);
        assertFalse(r.eligible());
        assertTrue(r.reasons().get(0).startsWith("Placement policy"), r.reasons().toString());
        ResponseStatusException e = assertThrows(ResponseStatusException.class, () -> applications.apply(s, regular2.getId(), null));
        assertEquals(403, e.getStatusCode().value());
        assertTrue(eligibility.evaluate(s, dream).eligible());

        // Upgrade to Dream: accepting it is allowed; then Dream drives close
        Offer d = select(s, dream);
        offers.accept(s, d.getId());
        assertFalse(eligibility.evaluate(s, drive(9.0)).eligible());

        // Two accepted offers = the default maximum, so even Super Dream closes
        // (accepted: Regular + Dream)
        var full = eligibility.evaluate(s, superDream);
        assertFalse(full.eligible());
        assertTrue(full.reasons().toString().contains("At most 2"), full.reasons().toString());

        // Revoking the Dream offer removes its placement; with one accepted Regular offer, Super Dream opens again
        offers.revoke(d.getId(), "Company withdrew the role");
        assertEquals(1, placements.findByStudent_IdOrderByCreatedAtDesc(s.getId()).size());
        assertTrue(eligibility.evaluate(s, superDream).eligible());
    }

    @Test
    void sameTierSecondOfferCannotBeAcceptedAndIsClosedAutomatically() {
        Student s = freshStudent(1);
        giveResume(s);
        Offer a = select(s, drive(5.0));
        Offer b = select(s, drive(6.5));   // both selected before answering either
        offers.accept(s, a.getId());
        Offer bNow = offerRepo.findById(b.getId()).orElseThrow();
        assertEquals(Enums.OfferStatus.DECLINED, bNow.getStatus(), "same-tier pending offer closes when another is accepted");
        assertThrows(ResponseStatusException.class, () -> offers.accept(s, b.getId()));
    }

    @Test
    void declinedAndExpiredOffersCountAndDeadlineIsEnforced() {
        Student s = freshStudent(2);
        giveResume(s);
        Opportunity next = drive(5.5);
        Offer o = select(s, drive(5.0));
        offers.decline(s, o.getId(), "Location");
        assertFalse(eligibility.evaluate(s, next).eligible(), "declining a Regular offer counts as holding it");
        assertTrue(placements.findByStudent_IdOrderByCreatedAtDesc(s.getId()).isEmpty());

        Student t = freshStudent(3);
        giveResume(t);
        Offer late = select(t, drive(5.0));
        late.setRespondBy(LocalDateTime.now().minusMinutes(1));
        offerRepo.save(late);
        ResponseStatusException e = assertThrows(ResponseStatusException.class, () -> offers.accept(t, late.getId()));
        assertEquals(409, e.getStatusCode().value());
        assertEquals(Enums.OfferStatus.EXPIRED, offerRepo.findById(late.getId()).orElseThrow().getStatus());

        // Someone else's offer can't be answered
        Student u = freshStudent(4);
        giveResume(u);
        Offer other = select(u, drive(5.0));
        assertThrows(ResponseStatusException.class, () -> offers.accept(t, other.getId()));

        // The sweep expires overdue offers
        other.setRespondBy(LocalDateTime.now().minusMinutes(5));
        offerRepo.save(other);
        assertTrue(offers.sweep() >= 1);
        assertEquals(Enums.OfferStatus.EXPIRED, offerRepo.findById(other.getId()).orElseThrow().getStatus());
    }

    @Test
    void missedDrivesDebarAutomaticallyAndAdminCanLift() {
        Student s = freshStudent(5);
        giveResume(s);
        Opportunity d1 = drive(5.0), d2 = drive(5.2), d3 = drive(5.4);
        Application a1 = applications.apply(s, d1.getId(), null);
        Application a2 = applications.apply(s, d2.getId(), null);
        applications.updateStatus(a1.getId(), null, null, false);
        assertTrue(policy.activeDebarment(s).isEmpty(), "one missed drive is below the limit");
        applications.updateStatus(a2.getId(), null, null, false);
        Debarment d = policy.activeDebarment(s).orElseThrow();
        assertTrue(d.isAutomatic());
        assertNotNull(d.getUntil());

        var r = eligibility.evaluate(s, d3);
        assertFalse(r.eligible());
        assertTrue(r.reasons().get(0).contains("did not appear"), r.reasons().toString());
        assertThrows(ResponseStatusException.class, () -> applications.apply(s, d3.getId(), null));

        debarments.lift(d.getId(), "Medical certificate submitted", "admin");
        assertTrue(eligibility.evaluate(s, d3).eligible());
        // The old no-shows don't immediately debar again
        assertTrue(debarments.checkNoShows(s).isEmpty());

        // Manual debarment
        Debarment manual = debarments.add(s.getPrn(), "Misconduct during the Trident aptitude test", null, "admin");
        assertNull(manual.getUntil());
        assertFalse(eligibility.evaluate(s, d3).eligible());
        assertThrows(ResponseStatusException.class, () -> debarments.add(s.getPrn(), "Second one", null, "admin"));
    }

    @Test
    void policySettingsAreValidated() {
        PolicyService.Policy p = policy.get();
        assertThrows(ResponseStatusException.class, () -> policy.save(new PolicyService.Policy(true, 10, 9, 2, true, true, 3, 2, 30, 0, false)));
        assertThrows(ResponseStatusException.class, () -> policy.save(new PolicyService.Policy(true, 8, 15, 0, true, true, 3, 2, 30, 0, false)));
        policy.save(p);
    }
}
