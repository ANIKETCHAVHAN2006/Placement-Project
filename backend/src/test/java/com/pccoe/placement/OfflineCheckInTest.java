package com.pccoe.placement;

import com.pccoe.placement.model.*;
import com.pccoe.placement.repo.*;
import com.pccoe.placement.security.JwtService;
import com.pccoe.placement.service.DriveDayService;
import com.pccoe.placement.service.DriveDayService.OfflineScan;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.web.server.ResponseStatusException;

import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/** Change 8: offline check-in. The list download, and uploading scans made without internet. */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:offlinecheckin;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "app.storage.documents-dir=target/offlinecheckin-storage/docs",
        "app.storage.logos-dir=target/offlinecheckin-storage/logos",
        "app.email-import.enabled=false"
})
class OfflineCheckInTest {
    @Autowired DriveDayService driveDay;
    @Autowired ApplicationRepository applications;
    @Autowired UserRepository users;
    @Autowired StudentRepository students;
    @Autowired JwtService jwt;

    private static OfflineScan qr(String id, String token, Instant at) { return new OfflineScan(id, null, token, null, at); }

    @Test
    void rosterAndSync() {
        Student demo = students.findByPrnIgnoreCase("23ME1001").orElseThrow();
        Application app = applications.findByStudentIdOrderByAppliedAtDesc(demo.getId()).stream()
                .filter(a -> a.getOpportunity().getCompany().getName().startsWith("Trident")).findFirst().orElseThrow();
        Long drive = app.getOpportunity().getId();
        User admin = users.findByUsernameIgnoreCase("admin").orElseThrow();
        User mech = users.findByUsernameIgnoreCase("coord.mech").orElseThrow();

        // The list: everyone for the admin, only Mechanical for the Mechanical coordinator
        @SuppressWarnings("unchecked") List<Map<String, Object>> all = (List<Map<String, Object>>) driveDay.roster(drive, admin).get("students");
        @SuppressWarnings("unchecked") List<Map<String, Object>> mine = (List<Map<String, Object>>) driveDay.roster(drive, mech).get("students");
        assertEquals(applications.findByOpportunityIdOrderByAppliedAtAsc(drive).size(), all.size());
        assertTrue(mine.size() < all.size() && !mine.isEmpty());
        assertTrue(mine.stream().allMatch(m -> m.get("department").equals(mech.getDepartment())));
        assertTrue(all.stream().anyMatch(m -> app.getId().equals(m.get("applicationId")) && "23ME1001".equals(m.get("prn"))));

        // A pass scanned 20 minutes ago keeps that time; uploading it again is harmless
        String token = (String) driveDay.pass(demo, app.getId()).get("token");
        Instant at = Instant.now().minus(20, ChronoUnit.MINUTES).truncatedTo(ChronoUnit.SECONDS);
        Map<String, Object> r = driveDay.sync(List.of(qr("a", token, at)), mech).get(0);
        assertEquals(true, r.get("ok"), String.valueOf(r.get("error")));
        assertEquals(false, r.get("alreadyCheckedIn"));
        Application saved = applications.findById(app.getId()).orElseThrow();
        assertEquals(LocalDateTime.ofInstant(at, ZoneId.systemDefault()), saved.getCheckedInAt());
        assertTrue(saved.getAppeared());
        assertEquals("coord.mech", saved.getCheckedInBy());
        assertEquals(true, driveDay.sync(List.of(qr("a", token, at)), mech).get(0).get("alreadyCheckedIn"));

        // Forged and foreign codes are refused, each on its own; the rest of the batch still goes through
        int mid = token.indexOf('.') + 5;
        String forged = token.substring(0, mid) + (token.charAt(mid) == 'A' ? 'B' : 'A') + token.substring(mid + 1);
        Application other = applications.findByOpportunityIdOrderByAppliedAtAsc(drive).stream()
                .filter(a -> a.getStudent().getDepartment().equals(mech.getDepartment()) && a.getCheckedInAt() == null).findFirst().orElseThrow();
        List<Map<String, Object>> batch = driveDay.sync(List.of(
                qr("f", forged, at),
                qr("s", jwt.issue(other.getId(), "x", "STUDENT", 60, "session-ish"), at),
                new OfflineScan("p", drive, null, other.getStudent().getPrn(), at),
                new OfflineScan("n", drive, null, "99XX9999", at)), mech);
        assertEquals(false, batch.get(0).get("ok"));
        assertTrue(String.valueOf(batch.get(0).get("error")).contains("not genuine"));
        assertEquals(false, batch.get(1).get("ok"));
        assertEquals(true, batch.get(2).get("ok"));
        assertEquals(false, batch.get(3).get("ok"));
        assertTrue(String.valueOf(batch.get(3).get("error")).contains("did not register"));

        // A pass that expired after it was scanned still counts; scanned after it expired, it doesn't
        Application[] two = applications.findByOpportunityIdOrderByAppliedAtAsc(drive).stream()
                .filter(a -> a.getStudent().getDepartment().equals(mech.getDepartment()) && a.getCheckedInAt() == null).limit(2).toArray(Application[]::new);
        String expired = jwt.issue(two[0].getId(), two[0].getStudent().getPrn(), "STUDENT", -1, "checkin");
        assertEquals(true, driveDay.sync(List.of(qr("e1", expired, Instant.now().minus(10, ChronoUnit.MINUTES))), mech).get(0).get("ok"));
        String expired2 = jwt.issue(two[1].getId(), two[1].getStudent().getPrn(), "STUDENT", -1, "checkin");
        Map<String, Object> late = driveDay.sync(List.of(qr("e2", expired2, Instant.now())), mech).get(0);
        assertEquals(false, late.get("ok"));
        assertTrue(String.valueOf(late.get("error")).contains("expired"));

        // The coordinator can't check in another branch's student offline either
        Application otherBranch = applications.findByOpportunityIdOrderByAppliedAtAsc(drive).stream()
                .filter(a -> !a.getStudent().getDepartment().equals(mech.getDepartment())).findFirst().orElseThrow();
        String otherToken = jwt.issue(otherBranch.getId(), otherBranch.getStudent().getPrn(), "STUDENT", 60, "checkin");
        assertEquals(false, driveDay.sync(List.of(qr("o", otherToken, at)), mech).get(0).get("ok"));

        // A phone clock far in the future is ignored
        Map<String, Object> fut = driveDay.sync(List.of(qr("t", otherToken, Instant.now().plus(2, ChronoUnit.DAYS))), admin).get(0);
        assertEquals(true, fut.get("ok"));
        assertTrue(Duration.between(applications.findById(otherBranch.getId()).orElseThrow().getCheckedInAt(), LocalDateTime.now()).abs().toMinutes() < 2);

        List<OfflineScan> tooMany = new ArrayList<>();
        for (int i = 0; i < 501; i++) tooMany.add(qr("x" + i, token, at));
        assertThrows(ResponseStatusException.class, () -> driveDay.sync(tooMany, admin));
    }
}
