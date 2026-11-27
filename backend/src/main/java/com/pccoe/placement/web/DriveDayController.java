package com.pccoe.placement.web;

import com.pccoe.placement.model.InterviewSlot;
import com.pccoe.placement.model.Opportunity;
import com.pccoe.placement.security.CurrentUser;
import com.pccoe.placement.service.DriveDayService;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/** Drive-day tools for the placement cell and department coordinators. */
@RestController
@RequestMapping("/api/driveday")
public class DriveDayController {
    private final DriveDayService driveDay;
    private final CurrentUser current;

    public DriveDayController(DriveDayService driveDay, CurrentUser current) {
        this.driveDay = driveDay;
        this.current = current;
    }

    @GetMapping("/drives")
    public List<Map<String, Object>> drives() { return driveDay.drives(current.user()); }

    public record Token(String token) {}

    @PostMapping("/checkin")
    public Map<String, Object> checkIn(@RequestBody Token t) { return driveDay.checkIn(t.token(), current.user()); }

    public record Manual(Long opportunityId, String prn) {}

    @PostMapping("/checkin/manual")
    public Map<String, Object> manual(@RequestBody Manual m) { return driveDay.checkInManual(m.opportunityId(), m.prn(), current.user()); }

    public record Live(String status, boolean notifyStudents) {}

    @GetMapping("/drives/{id}/roster")
    public Map<String, Object> roster(@PathVariable Long id) { return driveDay.roster(id, current.user()); }

    public record Sync(List<DriveDayService.OfflineScan> scans) {}

    @PostMapping("/checkin/sync")
    public Map<String, Object> sync(@RequestBody Sync s) { return Map.of("results", driveDay.sync(s.scans(), current.user())); }

    @PutMapping("/drives/{id}/live")
    public Opportunity live(@PathVariable Long id, @RequestBody Live l) { return driveDay.setLiveStatus(id, l.status(), l.notifyStudents(), current.user()); }

    @GetMapping("/drives/{id}/slots")
    public List<Map<String, Object>> slots(@PathVariable Long id) { return driveDay.slotsWithBookings(id); }

    @PostMapping("/drives/{id}/slots")
    public List<InterviewSlot> createSlots(@PathVariable Long id, @RequestBody DriveDayService.SlotBatch b) { return driveDay.createSlots(id, b, current.user()); }

    @DeleteMapping("/slots/{id}")
    public Map<String, Object> deleteSlot(@PathVariable Long id) { driveDay.deleteSlot(id, current.user()); return Map.of("deleted", id); }
}
