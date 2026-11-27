package com.pccoe.placement;

import com.pccoe.placement.model.*;
import com.pccoe.placement.repo.*;
import com.pccoe.placement.service.DriveDayService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/** Step 6: QR passes and check-in, coordinator scope, slot booking limits, live status. */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:drivetest;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "app.storage.documents-dir=target/drivetest-storage/docs",
        "app.storage.logos-dir=target/drivetest-storage/logos",
        "app.email-import.enabled=false"
})
class DriveDayTest {
    @Autowired DriveDayService driveDay;
    @Autowired ApplicationRepository applications;
    @Autowired UserRepository users;
    @Autowired StudentRepository students;

    @Test
    void passCheckInAndSlots() {
        Student demo = students.findByPrnIgnoreCase("23ME1001").orElseThrow();
        Application trident = applications.findByStudentIdOrderByAppliedAtDesc(demo.getId()).stream()
                .filter(a -> a.getOpportunity().getCompany().getName().startsWith("Trident")).findFirst().orElseThrow();
        User admin = users.findByUsernameIgnoreCase("admin").orElseThrow();
        User mechCoord = users.findByUsernameIgnoreCase("coord.mech").orElseThrow();

        String token = (String) driveDay.pass(demo, trident.getId()).get("token");
        int mid = token.indexOf('.') + 5;
        String tampered = token.substring(0, mid) + (token.charAt(mid) == 'A' ? 'B' : 'A') + token.substring(mid + 1);
        assertThrows(ResponseStatusException.class, () -> driveDay.checkIn(tampered, admin), "tampered pass");
        assertThrows(ResponseStatusException.class, () -> driveDay.checkIn("not-a-pass", admin));
        Map<String, Object> first = driveDay.checkIn(token, mechCoord);
        assertEquals(false, first.get("alreadyCheckedIn"));
        assertTrue(applications.findById(trident.getId()).orElseThrow().getAppeared());
        assertEquals(true, driveDay.checkIn(token, admin).get("alreadyCheckedIn"));

        // A coordinator can't check in another department's student
        Application other = applications.findByOpportunityIdOrderByAppliedAtAsc(trident.getOpportunity().getId()).stream()
                .filter(a -> !a.getStudent().getDepartment().equals(mechCoord.getDepartment())).findFirst().orElseThrow();
        assertThrows(ResponseStatusException.class, () -> driveDay.checkInManual(other.getOpportunity().getId(), other.getStudent().getPrn(), mechCoord));
        assertEquals(false, driveDay.checkInManual(other.getOpportunity().getId(), other.getStudent().getPrn(), admin).get("alreadyCheckedIn"));

        // Slots: the demo student is in the TEST round and the seeded slots are for TEST
        @SuppressWarnings("unchecked")
        List<InterviewSlot> open = (List<InterviewSlot>) driveDay.slotsForStudent(demo, trident.getId()).get("slots");
        assertFalse(open.isEmpty());
        driveDay.book(demo, trident.getId(), open.get(0).getId());
        driveDay.book(demo, trident.getId(), open.get(1).getId());   // change: the first seat is released
        List<Map<String, Object>> withBookings = driveDay.slotsWithBookings(trident.getOpportunity().getId());
        assertEquals(0, ((InterviewSlot) withBookings.get(0).get("slot")).getBooked());
        assertEquals(1, ((InterviewSlot) withBookings.get(1).get("slot")).getBooked());

        // A full slot can't be booked; a slot for another round can't be booked
        List<InterviewSlot> one = driveDay.createSlots(trident.getOpportunity().getId(),
                new DriveDayService.SlotBatch(Enums.ApplicationStatus.TEST, LocalDateTime.now().plusDays(3), 30, 1, 1, "Room 1"), admin);
        Student s2 = other.getStudent();
        Application a2 = other;
        a2.setStatus(Enums.ApplicationStatus.TEST);
        applications.save(a2);
        driveDay.book(s2, a2.getId(), one.get(0).getId());
        assertThrows(ResponseStatusException.class, () -> driveDay.book(demo, trident.getId(), one.get(0).getId()));
        List<InterviewSlot> hr = driveDay.createSlots(trident.getOpportunity().getId(),
                new DriveDayService.SlotBatch(Enums.ApplicationStatus.HR_INTERVIEW, LocalDateTime.now().plusDays(3), 30, 1, 5, "Room 2"), admin);
        assertThrows(ResponseStatusException.class, () -> driveDay.book(demo, trident.getId(), hr.get(0).getId()));
        // Slots closing within the hour can't be booked
        List<InterviewSlot> soon = driveDay.createSlots(trident.getOpportunity().getId(),
                new DriveDayService.SlotBatch(Enums.ApplicationStatus.TEST, LocalDateTime.now().plusMinutes(30), 30, 1, 5, "Room 3"), admin);
        assertThrows(ResponseStatusException.class, () -> driveDay.book(demo, trident.getId(), soon.get(0).getId()));

        // Deleting a slot frees the booking
        driveDay.deleteSlot(one.get(0).getId(), admin);
        assertNull(applications.findById(a2.getId()).orElseThrow().getSlotId());

        assertEquals("Round 2 in Lab 3", driveDay.setLiveStatus(trident.getOpportunity().getId(), "Round 2 in Lab 3", true, admin).getLiveStatus());
        // Someone else's application: no pass
        assertThrows(ResponseStatusException.class, () -> driveDay.pass(demo, a2.getId()));
    }
}
