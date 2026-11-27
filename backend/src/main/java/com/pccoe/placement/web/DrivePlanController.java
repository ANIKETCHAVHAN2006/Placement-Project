package com.pccoe.placement.web;

import com.pccoe.placement.model.DriveVisit;
import com.pccoe.placement.model.Enums;
import com.pccoe.placement.model.InterviewPanel;
import com.pccoe.placement.model.Venue;
import com.pccoe.placement.security.CurrentUser;
import com.pccoe.placement.service.DrivePlanService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/** Drive planning for the placement cell: rooms and labs, room bookings, interview panels, the visiting team. */
@RestController
@RequestMapping("/api/admin")
public class DrivePlanController {
    private final DrivePlanService plan;
    private final CurrentUser current;

    public DrivePlanController(DrivePlanService plan, CurrentUser current) {
        this.plan = plan;
        this.current = current;
    }

    @GetMapping("/venues")
    public List<Venue> venues() { return plan.venues(current.user()); }

    @PostMapping("/venues")
    public Venue addVenue(@RequestBody DrivePlanService.VenueInput in) { return plan.saveVenue(null, in, current.user()); }

    @PutMapping("/venues/{id}")
    public Venue updateVenue(@PathVariable Long id, @RequestBody DrivePlanService.VenueInput in) { return plan.saveVenue(id, in, current.user()); }

    @GetMapping("/venues/board")
    public Map<String, Object> board(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate day) { return plan.board(day, current.user()); }

    @GetMapping("/opportunities/{id}/plan")
    public Map<String, Object> get(@PathVariable Long id) { return plan.plan(id, current.user()); }

    @PostMapping("/opportunities/{id}/plan/bookings")
    public Map<String, Object> book(@PathVariable Long id, @RequestBody DrivePlanService.BookingInput in) { return plan.book(id, null, in, current.user()); }

    @PutMapping("/opportunities/{id}/plan/bookings/{bookingId}")
    public Map<String, Object> rebook(@PathVariable Long id, @PathVariable Long bookingId, @RequestBody DrivePlanService.BookingInput in) {
        return plan.book(id, bookingId, in, current.user());
    }

    @DeleteMapping("/opportunities/{id}/plan/bookings/{bookingId}")
    public Map<String, Object> release(@PathVariable Long id, @PathVariable Long bookingId) {
        plan.cancelBooking(id, bookingId, current.user());
        return Map.of("deleted", bookingId);
    }

    @PostMapping("/opportunities/{id}/plan/panels")
    public InterviewPanel addPanel(@PathVariable Long id, @RequestBody DrivePlanService.PanelInput in) { return plan.savePanel(id, null, in, current.user()); }

    @PutMapping("/opportunities/{id}/plan/panels/{panelId}")
    public InterviewPanel updatePanel(@PathVariable Long id, @PathVariable Long panelId, @RequestBody DrivePlanService.PanelInput in) {
        return plan.savePanel(id, panelId, in, current.user());
    }

    @DeleteMapping("/opportunities/{id}/plan/panels/{panelId}")
    public Map<String, Object> deletePanel(@PathVariable Long id, @PathVariable Long panelId) {
        plan.deletePanel(id, panelId, current.user());
        return Map.of("deleted", panelId);
    }

    public record Assign(Enums.ApplicationStatus round, boolean keepExisting, boolean notifyStudents) {}

    @PostMapping("/opportunities/{id}/plan/assign")
    public Map<String, Object> assign(@PathVariable Long id, @RequestBody Assign a) {
        return plan.assign(id, a.round(), a.keepExisting(), a.notifyStudents(), current.user());
    }

    public record Move(Long applicationId, Long panelId) {}

    @PostMapping("/opportunities/{id}/plan/move")
    public Map<String, Object> move(@PathVariable Long id, @RequestBody Move m) {
        plan.move(id, m.applicationId(), m.panelId(), current.user());
        return Map.of("ok", true);
    }

    @PutMapping("/opportunities/{id}/plan/visit")
    public DriveVisit visit(@PathVariable Long id, @RequestBody DriveVisit in) { return plan.saveVisit(id, in, current.user()); }
}
