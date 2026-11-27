package com.pccoe.placement;

import com.pccoe.placement.model.*;
import com.pccoe.placement.repo.*;
import com.pccoe.placement.service.ApplicationService;
import com.pccoe.placement.service.DrivePlanService;
import com.pccoe.placement.service.DrivePlanService.*;
import com.pccoe.placement.service.RecruiterService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/** Change 9: rooms and labs with clash checks, interview panels and assignment, the visiting team's plan. */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:driveplan;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "app.storage.documents-dir=target/driveplan-storage/docs",
        "app.storage.logos-dir=target/driveplan-storage/logos",
        "app.email-import.enabled=false"
})
class DrivePlanTest {
    @Autowired DrivePlanService plan;
    @Autowired ApplicationService applicationService;
    @Autowired ApplicationRepository applications;
    @Autowired OpportunityRepository opportunities;
    @Autowired UserRepository users;
    @Autowired StudentRepository students;
    @Autowired NotificationRepository notifications;
    @Autowired RecruiterService recruiters;

    @Test
    @SuppressWarnings("unchecked")
    void roomsPanelsAndVisit() {
        User admin = users.findByUsernameIgnoreCase("admin").orElseThrow();
        Student demo = students.findByPrnIgnoreCase("23ME1001").orElseThrow();
        Application app = applications.findByStudentIdOrderByAppliedAtDesc(demo.getId()).stream()
                .filter(a -> a.getOpportunity().getCompany().getName().startsWith("Trident")).findFirst().orElseThrow();
        Opportunity trident = app.getOpportunity();
        Opportunity other = opportunities.findAll().stream().filter(o -> !o.getId().equals(trident.getId())).findFirst().orElseThrow();

        // Seeded plan: rooms, bookings, two panels with the TEST round shared between them
        Map<String, Object> p = plan.plan(trident.getId(), admin);
        assertEquals(6, ((List<?>) p.get("bookings")).size());
        List<Map<String, Object>> panels = (List<Map<String, Object>>) p.get("panels");
        assertEquals(2, panels.size());
        long inTest = applications.findByOpportunityIdOrderByAppliedAtAsc(trident.getId()).stream().filter(a -> a.getStatus() == Enums.ApplicationStatus.TEST).count();
        int a1 = ((List<?>) panels.get(0).get("students")).size(), a2 = ((List<?>) panels.get(1).get("students")).size();
        assertEquals(inTest, a1 + a2);
        assertTrue(Math.abs(a1 - a2) <= 1, "panels are balanced");

        // The student sees their panel and room
        Map<String, Object> view = applicationService.forStudent(demo).stream().filter(m -> m.get("id").equals(app.getId())).findFirst().orElseThrow();
        Map<String, Object> panel = (Map<String, Object>) view.get("panel");
        assertNotNull(panel);
        assertTrue(String.valueOf(panel.get("venue")).startsWith("Interview cabin"));

        // A room can't be double-booked, even by another drive; touching times are fine
        Venue labA = plan.venues(admin).stream().filter(v -> v.getName().equals("Lab A-201")).findFirst().orElseThrow();
        LocalDate day = LocalDate.now().plusDays(2);
        ResponseStatusException clash = assertThrows(ResponseStatusException.class, () ->
                plan.book(other.getId(), null, new BookingInput(labA.getId(), "Coding test", day.atTime(11, 0), day.atTime(13, 0), null), admin));
        assertEquals(409, clash.getStatusCode().value());
        assertTrue(clash.getReason().contains("Trident"));
        plan.book(other.getId(), null, new BookingInput(labA.getId(), "Coding test", day.atTime(12, 30), day.atTime(14, 0), null), admin);
        assertThrows(ResponseStatusException.class, () -> plan.book(other.getId(), null, new BookingInput(labA.getId(), "x", day.atTime(14, 0), day.atTime(13, 0), null), admin));

        // Room board for the day lists both drives' bookings
        Map<String, Object> board = plan.board(day, admin);
        assertEquals(7, ((List<?>) board.get("bookings")).size());

        // Moving a student and re-assigning with "keep existing"
        Long panel2 = ((InterviewPanel) panels.get(1).get("panel")).getId();
        plan.move(trident.getId(), app.getId(), panel2, admin);
        plan.assign(trident.getId(), Enums.ApplicationStatus.TEST, true, false, admin);
        assertEquals(panel2, applications.findById(app.getId()).orElseThrow().getPanelId(), "keepExisting leaves students where they are");
        // A student not in that round can't go to the panel
        Application notInRound = applications.findByOpportunityIdOrderByAppliedAtAsc(trident.getId()).stream()
                .filter(a -> a.getStatus() != Enums.ApplicationStatus.TEST).findFirst().orElseThrow();
        assertThrows(ResponseStatusException.class, () -> plan.move(trident.getId(), notInRound.getId(), panel2, admin));

        // Notifying: a new panel and a fresh assignment tells each moved student their room
        long before = notifications.count();
        plan.savePanel(trident.getId(), null, new PanelInput("Panel 3", Enums.ApplicationStatus.TEST, labA.getId(), day.atTime(15, 0), null, null, null, null), admin);
        Map<String, Object> r = plan.assign(trident.getId(), Enums.ApplicationStatus.TEST, false, true, admin);
        assertTrue((Integer) r.get("assigned") > 0);
        assertEquals(before + (Integer) r.get("assigned"), notifications.count());

        // Deleting a panel frees its students
        plan.deletePanel(trident.getId(), panel2, admin);
        assertTrue(applications.findByOpportunityIdOrderByAppliedAtAsc(trident.getId()).stream().noneMatch(a -> panel2.equals(a.getPanelId())));

        // Visit: the company fills in its part; it can't touch the college's fields and sees no student data
        User hr = users.findByUsernameIgnoreCase("hr@cloudpeak.example.com").orElseThrow();
        Opportunity cloudpeak = recruiters.ownDrive(hr, opportunities.findAll().stream().filter(o -> o.getCompany().getName().startsWith("CloudPeak")).findFirst().orElseThrow().getId());
        DriveVisit in = new DriveVisit();
        in.setTeamSize(3);
        in.setArrivalAt(LocalDateTime.now().plusDays(5).withHour(9));
        in.setTravelMode("TRAIN");
        in.setStayAt("Should be ignored");
        in.setMeals(5);
        Map<String, Object> rv = plan.saveVisitByRecruiter(cloudpeak, in, hr);
        assertEquals(3, ((Map<String, Object>) rv.get("visit")).get("teamSize"));
        assertNull(((Map<String, Object>) rv.get("college")).get("stayAt"));
        assertFalse(rv.toString().contains("23ME"), "no student data for the company");
        plan.saveVisitByRecruiter(cloudpeak, new DriveVisit(), hr);   // empty form (no travel mode) is fine
        plan.saveVenue(null, new VenueInput("Room X", null, null, null, null, null, null, null), admin);   // no type given
        Map<String, Object> adminSide = plan.plan(cloudpeak.getId(), admin);
        assertNotNull(((DriveVisit) adminSide.get("visit")).getRecruiterUpdatedAt());
        assertEquals(9, ((DriveVisit) plan.plan(trident.getId(), admin).get("visit")).getChecklist().size());

        // Bad input
        DriveVisit backwards = new DriveVisit();
        backwards.setArrivalAt(LocalDateTime.now().plusDays(2));
        backwards.setDepartureAt(LocalDateTime.now().plusDays(1));
        assertThrows(ResponseStatusException.class, () -> plan.saveVisit(trident.getId(), backwards, admin));
        assertThrows(ResponseStatusException.class, () -> plan.savePanel(trident.getId(), null, new PanelInput("P", Enums.ApplicationStatus.SELECTED, null, null, null, null, null, null), admin));
    }
}
