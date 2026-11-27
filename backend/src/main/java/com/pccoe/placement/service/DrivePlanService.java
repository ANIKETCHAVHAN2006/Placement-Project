package com.pccoe.placement.service;

import com.pccoe.placement.i18n.LocalizedText;
import com.pccoe.placement.i18n.Msg;
import com.pccoe.placement.model.*;
import com.pccoe.placement.repo.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Drive planning: the college's rooms and labs (with clash checks), interview panels and who goes to which, and the
 * visiting company team's travel, stay and food, with a checklist for the day.
 */
@Service
public class DrivePlanService {
    public static final List<String> DEFAULT_CHECKLIST = List.of(
            "Rooms booked and keys arranged",
            "Labs: computers, internet and test link checked",
            "Projector and microphone for the pre-placement talk",
            "Pickup arranged",
            "Guest house / hotel booked",
            "Lunch and tea ordered",
            "Student volunteers briefed",
            "Printed list of registered students",
            "Thank-you memento");
    static final List<String> TRAVEL = List.of("CAR", "TRAIN", "FLIGHT", "BUS", "OTHER");
    private static final DateTimeFormatter HM = DateTimeFormatter.ofPattern("d MMM, h:mm a");
    private static final Set<Enums.ApplicationStatus> NOT_ROUNDS = EnumSet.of(Enums.ApplicationStatus.REJECTED, Enums.ApplicationStatus.SELECTED,
            Enums.ApplicationStatus.JOINED, Enums.ApplicationStatus.WAITLISTED);

    private final VenueRepository venues;
    private final VenueBookingRepository bookings;
    private final InterviewPanelRepository panels;
    private final DriveVisitRepository visits;
    private final OpportunityRepository opportunities;
    private final ApplicationRepository applications;
    private final NotificationService notifications;
    private final AuditService audit;

    public DrivePlanService(VenueRepository venues, VenueBookingRepository bookings, InterviewPanelRepository panels, DriveVisitRepository visits,
                            OpportunityRepository opportunities, ApplicationRepository applications, NotificationService notifications, AuditService audit) {
        this.venues = venues;
        this.bookings = bookings;
        this.panels = panels;
        this.visits = visits;
        this.opportunities = opportunities;
        this.applications = applications;
        this.notifications = notifications;
        this.audit = audit;
    }

    private static ResponseStatusException bad(String m) { return new ResponseStatusException(HttpStatus.BAD_REQUEST, m); }
    private static String trim(String s, int max) { if (s == null) return null; s = s.trim(); return s.isEmpty() ? null : s.length() > max ? s.substring(0, max) : s; }
    private Opportunity drive(Long id) { return opportunities.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND)); }
    private static boolean sees(User u, Venue v) {
        return u.getCollege() == null || u.getCollege().isBlank() || v.getCollege() == null || v.getCollege().isBlank() || u.getCollege().equalsIgnoreCase(v.getCollege());
    }
    private static String label(Venue v) { return v.getBuilding() == null ? v.getName() : v.getName() + ", " + v.getBuilding(); }

    // ------------------------------------------------------------------ rooms and labs

    public record VenueInput(String name, String building, String kind, Integer capacity, Integer computers, String notes, Boolean active, String college) {}

    public List<Venue> venues(User u) { return venues.findAllByOrderByBuildingAscNameAsc().stream().filter(v -> sees(u, v)).toList(); }

    @Transactional
    public Venue saveVenue(Long id, VenueInput in, User u) {
        Venue v = id == null ? new Venue() : venues.findById(id).filter(x -> sees(u, x)).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        String name = trim(in.name(), 100);
        if (name == null) throw bad("Give the room a name, e.g. Lab A-204");
        v.setName(name);
        v.setBuilding(trim(in.building(), 100));
        v.setKind(in.kind() != null && Venue.KINDS.contains(in.kind()) ? in.kind() : "CLASSROOM");
        v.setCapacity(Math.max(1, Math.min(2000, in.capacity() == null ? 30 : in.capacity())));
        v.setComputers(Math.max(0, Math.min(2000, in.computers() == null ? 0 : in.computers())));
        v.setNotes(trim(in.notes(), 500));
        v.setActive(in.active() == null || in.active());
        // a college-limited officer can only add rooms of their own college
        v.setCollege(u.getCollege() != null && !u.getCollege().isBlank() ? u.getCollege() : trim(in.college(), 50));
        venues.save(v);
        audit.logAs(u.getUsername(), id == null ? "VENUE_ADDED" : "VENUE_UPDATED", label(v));
        return v;
    }

    /** Rooms and their bookings on one day, for the room board. */
    public Map<String, Object> board(LocalDate day, User u) {
        List<Venue> vs = venues(u).stream().filter(Venue::isActive).toList();
        Set<Long> ids = vs.stream().map(Venue::getId).collect(Collectors.toSet());
        List<Map<String, Object>> bs = new ArrayList<>();
        for (VenueBooking b : bookings.findByStartsAtBeforeAndEndsAtAfterOrderByStartsAtAsc(day.plusDays(1).atStartOfDay(), day.atStartOfDay()))
            if (ids.contains(b.getVenueId())) bs.add(bookingView(b, null));
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("day", day);
        m.put("venues", vs);
        m.put("bookings", bs);
        return m;
    }

    private Map<String, Object> bookingView(VenueBooking b, Map<Long, Venue> cache) {
        Venue v = cache != null ? cache.get(b.getVenueId()) : venues.findById(b.getVenueId()).orElse(null);
        Opportunity o = opportunities.findById(b.getOpportunityId()).orElse(null);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", b.getId());
        m.put("venueId", b.getVenueId());
        m.put("venue", v == null ? "?" : label(v));
        m.put("capacity", v == null ? null : v.getCapacity());
        m.put("computers", v == null ? null : v.getComputers());
        m.put("opportunityId", b.getOpportunityId());
        m.put("drive", o == null ? "?" : o.getCompany().getName() + " (" + o.getRole() + ")");
        m.put("purpose", b.getPurpose());
        m.put("startsAt", b.getStartsAt());
        m.put("endsAt", b.getEndsAt());
        m.put("notes", b.getNotes());
        return m;
    }

    // ------------------------------------------------------------------ a drive's plan

    public Map<String, Object> plan(Long opportunityId, User u) {
        Opportunity o = drive(opportunityId);
        Map<Long, Venue> vmap = venues.findAll().stream().collect(Collectors.toMap(Venue::getId, v -> v));
        List<Application> apps = applications.findByOpportunityIdOrderByAppliedAtAsc(opportunityId);
        Map<String, Long> rounds = new LinkedHashMap<>();
        for (Enums.ApplicationStatus s : Enums.ApplicationStatus.values())
            if (!NOT_ROUNDS.contains(s)) rounds.put(s.name(), apps.stream().filter(a -> a.getStatus() == s).count());
        Map<Long, List<Application>> byPanel = apps.stream().filter(a -> a.getPanelId() != null).collect(Collectors.groupingBy(Application::getPanelId));
        List<Map<String, Object>> ps = new ArrayList<>();
        for (InterviewPanel p : panels.findByOpportunityIdOrderByNameAsc(opportunityId)) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("panel", p);
            Venue v = p.getVenueId() == null ? null : vmap.get(p.getVenueId());
            m.put("venue", v == null ? null : label(v));
            m.put("students", byPanel.getOrDefault(p.getId(), List.of()).stream()
                    .filter(a -> a.getStatus() == p.getRound())
                    .map(a -> Map.of("applicationId", a.getId(), "prn", a.getStudent().getPrn(), "name", a.getStudent().getName(),
                            "department", a.getStudent().getDepartment(), "checkedIn", a.getCheckedInAt() != null)).toList());
            ps.add(m);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("drive", Map.of("id", o.getId(), "company", o.getCompany().getName(), "role", o.getRole(), "status", o.getStatus(),
                "driveDate", o.getDriveDate() == null ? "" : o.getDriveDate().toString()));
        out.put("rounds", rounds);
        out.put("bookings", bookings.findByOpportunityIdOrderByStartsAtAsc(opportunityId).stream().map(b -> bookingView(b, vmap)).toList());
        out.put("panels", ps);
        out.put("unassigned", apps.stream().filter(a -> !NOT_ROUNDS.contains(a.getStatus()) && a.getStatus() != Enums.ApplicationStatus.REGISTERED)
                .filter(a -> a.getPanelId() == null || ps.stream().noneMatch(m -> ((InterviewPanel) m.get("panel")).getId().equals(a.getPanelId())
                        && ((InterviewPanel) m.get("panel")).getRound() == a.getStatus()))
                .collect(Collectors.groupingBy(a -> a.getStatus().name(), LinkedHashMap::new, Collectors.counting())));
        out.put("visit", visitFor(o));
        out.put("venues", venues(u).stream().filter(Venue::isActive).toList());
        return out;
    }

    // ------------------------------------------------------------------ room bookings

    public record BookingInput(Long venueId, String purpose, LocalDateTime startsAt, LocalDateTime endsAt, String notes) {}

    @Transactional
    public Map<String, Object> book(Long opportunityId, Long bookingId, BookingInput in, User u) {
        Opportunity o = drive(opportunityId);
        VenueBooking b = bookingId == null ? new VenueBooking() : bookings.findById(bookingId).filter(x -> x.getOpportunityId().equals(opportunityId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        Venue v = in.venueId() == null ? null : venues.findById(in.venueId()).filter(x -> sees(u, x)).orElse(null);
        if (v == null || !v.isActive()) throw bad("Choose a room");
        String purpose = trim(in.purpose(), 150);
        if (purpose == null) throw bad("Say what the room is for, e.g. Aptitude test");
        if (in.startsAt() == null || in.endsAt() == null || !in.endsAt().isAfter(in.startsAt())) throw bad("The booking must end after it starts");
        if (in.endsAt().isAfter(in.startsAt().plusHours(14))) throw bad("Book a room for one day at a time");
        for (VenueBooking x : bookings.findByVenueIdAndStartsAtBeforeAndEndsAtAfter(v.getId(), in.endsAt(), in.startsAt())) {
            if (x.getId().equals(b.getId())) continue;
            Opportunity other = opportunities.findById(x.getOpportunityId()).orElse(null);
            throw new ResponseStatusException(HttpStatus.CONFLICT, label(v) + " is already booked " + x.getStartsAt().format(HM) + " to "
                    + x.getEndsAt().format(DateTimeFormatter.ofPattern("h:mm a")) + " for " + (other == null ? "another drive" : other.getCompany().getName())
                    + " (" + x.getPurpose() + "). Pick another room or time.");
        }
        b.setVenueId(v.getId());
        b.setOpportunityId(opportunityId);
        b.setPurpose(purpose);
        b.setStartsAt(in.startsAt());
        b.setEndsAt(in.endsAt());
        b.setNotes(trim(in.notes(), 500));
        if (bookingId == null) b.setCreatedBy(u.getUsername());
        bookings.save(b);
        audit.logAs(u.getUsername(), "ROOM_BOOKED", label(v) + " for " + o.getCompany().getName() + " (" + purpose + "), " + in.startsAt().format(HM));
        return bookingView(b, null);
    }

    @Transactional
    public void cancelBooking(Long opportunityId, Long bookingId, User u) {
        VenueBooking b = bookings.findById(bookingId).filter(x -> x.getOpportunityId().equals(opportunityId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        bookings.delete(b);
        audit.logAs(u.getUsername(), "ROOM_RELEASED", bookingView(b, null).get("venue") + ", " + b.getStartsAt().format(HM));
    }

    // ------------------------------------------------------------------ interview panels

    public record PanelInput(String name, Enums.ApplicationStatus round, Long venueId, LocalDateTime startsAt, String interviewers,
                             String facultyCoordinator, String volunteers, String notes) {}

    @Transactional
    public InterviewPanel savePanel(Long opportunityId, Long panelId, PanelInput in, User u) {
        drive(opportunityId);
        InterviewPanel p = panelId == null ? new InterviewPanel() : panels.findById(panelId).filter(x -> x.getOpportunityId().equals(opportunityId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        String name = trim(in.name(), 60);
        if (name == null) throw bad("Name the panel, e.g. Panel 1");
        if (in.round() == null || NOT_ROUNDS.contains(in.round()) || in.round() == Enums.ApplicationStatus.REGISTERED)
            throw bad("Choose the round this panel takes (shortlisted, test, technical or HR interview)");
        if (in.venueId() != null && venues.findById(in.venueId()).filter(x -> sees(u, x)).isEmpty()) throw bad("Unknown room");
        if (panelId != null && p.getRound() != in.round())   // students assigned for another round no longer belong here
            applications.findByOpportunityIdOrderByAppliedAtAsc(opportunityId).stream().filter(a -> panelId.equals(a.getPanelId()))
                    .forEach(a -> { a.setPanelId(null); applications.save(a); });
        p.setOpportunityId(opportunityId);
        p.setName(name);
        p.setRound(in.round());
        p.setVenueId(in.venueId());
        p.setStartsAt(in.startsAt());
        p.setInterviewers(trim(in.interviewers(), 1000));
        p.setFacultyCoordinator(trim(in.facultyCoordinator(), 150));
        p.setVolunteers(trim(in.volunteers(), 500));
        p.setNotes(trim(in.notes(), 500));
        panels.save(p);
        audit.logAs(u.getUsername(), panelId == null ? "PANEL_ADDED" : "PANEL_UPDATED", name + " #" + opportunityId);
        return p;
    }

    @Transactional
    public void deletePanel(Long opportunityId, Long panelId, User u) {
        InterviewPanel p = panels.findById(panelId).filter(x -> x.getOpportunityId().equals(opportunityId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        applications.findByOpportunityIdOrderByAppliedAtAsc(opportunityId).stream().filter(a -> panelId.equals(a.getPanelId()))
                .forEach(a -> { a.setPanelId(null); applications.save(a); });
        panels.delete(p);
        audit.logAs(u.getUsername(), "PANEL_DELETED", p.getName() + " #" + opportunityId);
    }

    /**
     * Shares the students of a round between that round's panels, evenly. With keepExisting, students already on one of
     * the round's panels stay there and only the others are placed (on the emptiest panel). Students whose panel changed
     * can be notified with the room and time.
     */
    @Transactional
    public Map<String, Object> assign(Long opportunityId, Enums.ApplicationStatus round, boolean keepExisting, boolean notify, User u) {
        Opportunity o = drive(opportunityId);
        List<InterviewPanel> ps = panels.findByOpportunityIdOrderByNameAsc(opportunityId).stream().filter(p -> p.getRound() == round).toList();
        if (ps.isEmpty()) throw bad("Add a panel for this round first");
        Set<Long> ids = ps.stream().map(InterviewPanel::getId).collect(Collectors.toSet());
        Map<Long, Integer> load = new LinkedHashMap<>();
        ps.forEach(p -> load.put(p.getId(), 0));
        Map<Long, InterviewSlot> slotTimes = new HashMap<>();
        List<Application> inRound = applications.findByOpportunityIdOrderByAppliedAtAsc(opportunityId).stream().filter(a -> a.getStatus() == round).collect(Collectors.toList());
        // by booked slot time (if any), then PRN, so a panel's list follows the order students arrive
        inRound.sort(Comparator.comparing((Application a) -> a.getSlotId() == null ? Long.MAX_VALUE : a.getSlotId()).thenComparing(a -> a.getStudent().getPrn()));
        List<Application> toPlace = new ArrayList<>();
        for (Application a : inRound) {
            if (keepExisting && a.getPanelId() != null && ids.contains(a.getPanelId())) load.merge(a.getPanelId(), 1, Integer::sum);
            else toPlace.add(a);
        }
        List<Application> changed = new ArrayList<>();
        for (Application a : toPlace) {
            Long best = load.entrySet().stream().min(Map.Entry.comparingByValue()).orElseThrow().getKey();
            load.merge(best, 1, Integer::sum);
            if (!best.equals(a.getPanelId())) { a.setPanelId(best); applications.save(a); changed.add(a); }
        }
        if (notify && !changed.isEmpty()) {
            Map<Long, InterviewPanel> byId = ps.stream().collect(Collectors.toMap(InterviewPanel::getId, p -> p));
            for (Application a : changed) {
                InterviewPanel p = byId.get(a.getPanelId());
                List<Msg> body = new ArrayList<>();
                Venue v = p.getVenueId() == null ? null : venues.findById(p.getVenueId()).orElse(null);
                if (v != null) body.add(Msg.of("panel.room", "room", label(v)));
                if (p.getStartsAt() != null) body.add(Msg.of("panel.time", "time", p.getStartsAt().toString()));
                if (body.isEmpty()) body.add(Msg.of("panel.later"));
                notifications.notify(a.getStudent(), Enums.NotificationType.INTERVIEW_SCHEDULED,
                        LocalizedText.of(Msg.of("panel.title", "company", o.getCompany().getName(), "panel", p.getName()), body.toArray(Msg[]::new)), "/applications");
            }
        }
        audit.logAs(u.getUsername(), "PANELS_ASSIGNED", o.getCompany().getName() + " " + round + ": " + changed.size() + " students placed");
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("assigned", changed.size());
        out.put("load", load);
        return out;
    }

    /** Moves one student to a panel (or off all panels with panelId null). */
    @Transactional
    public void move(Long opportunityId, Long applicationId, Long panelId, User u) {
        Application a = applications.findById(applicationId).filter(x -> x.getOpportunity().getId().equals(opportunityId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (panelId != null) {
            InterviewPanel p = panels.findById(panelId).filter(x -> x.getOpportunityId().equals(opportunityId)).orElseThrow(() -> bad("Unknown panel"));
            if (p.getRound() != a.getStatus()) throw bad(a.getStudent().getName() + " is not in the round this panel takes");
        }
        a.setPanelId(panelId);
        applications.save(a);
        audit.logAs(u.getUsername(), "PANEL_MOVE", a.getStudent().getPrn() + " -> " + panelId);
    }

    /** What a student sees: their panel's name, room and start time. */
    public Map<String, Object> panelForStudent(Application a) {
        if (a.getPanelId() == null) return null;
        InterviewPanel p = panels.findById(a.getPanelId()).orElse(null);
        if (p == null || p.getRound() != a.getStatus()) return null;
        Venue v = p.getVenueId() == null ? null : venues.findById(p.getVenueId()).orElse(null);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("name", p.getName());
        m.put("venue", v == null ? null : label(v));
        m.put("startsAt", p.getStartsAt());
        return m;
    }

    // ------------------------------------------------------------------ the visiting team

    private DriveVisit visitFor(Opportunity o) {
        return visits.findByOpportunityId(o.getId()).orElseGet(() -> {
            DriveVisit v = new DriveVisit();
            v.setOpportunityId(o.getId());
            List<Map<String, String>> list = new ArrayList<>();
            for (String item : DEFAULT_CHECKLIST) list.add(new LinkedHashMap<>(Map.of("item", item, "done", "false")));
            v.setChecklist(list);
            return v;
        });
    }

    /** Fields both the placement cell and the company may fill in. */
    private static void companyPart(DriveVisit v, DriveVisit in) {
        v.setTeamSize(in.getTeamSize() == null ? null : Math.max(0, Math.min(100, in.getTeamSize())));
        v.setTeamMembers(trim(in.getTeamMembers(), 5000));
        v.setArrivalAt(in.getArrivalAt());
        v.setDepartureAt(in.getDepartureAt());
        v.setTravelMode(in.getTravelMode() != null && TRAVEL.contains(in.getTravelMode()) ? in.getTravelMode() : null);
        v.setTravelDetails(trim(in.getTravelDetails(), 200));
        v.setPickupNeeded(in.isPickupNeeded());
        v.setStayNeeded(in.isStayNeeded());
        v.setStayNights(in.getStayNights() == null ? null : Math.max(0, Math.min(30, in.getStayNights())));
        v.setMeals(in.getMeals() == null ? null : Math.max(0, Math.min(500, in.getMeals())));
        v.setDietaryNotes(trim(in.getDietaryNotes(), 300));
        v.setEquipment(trim(in.getEquipment(), 500));
    }

    @Transactional
    public DriveVisit saveVisit(Long opportunityId, DriveVisit in, User u) {
        Opportunity o = drive(opportunityId);
        DriveVisit v = visitFor(o);
        if (in.getDepartureAt() != null && in.getArrivalAt() != null && in.getDepartureAt().isBefore(in.getArrivalAt())) throw bad("Departure is before arrival");
        companyPart(v, in);
        v.setPickupPoint(trim(in.getPickupPoint(), 200));
        v.setPickupBy(trim(in.getPickupBy(), 150));
        v.setStayAt(trim(in.getStayAt(), 200));
        v.setFacultyHost(trim(in.getFacultyHost(), 150));
        v.setHostPhone(trim(in.getHostPhone(), 20));
        v.setNotes(trim(in.getNotes(), 10000));
        List<Map<String, String>> list = new ArrayList<>();
        if (in.getChecklist() != null) for (Map<String, String> x : in.getChecklist()) {
            String item = trim(x.get("item"), 200);
            if (item == null) continue;
            Map<String, String> m = new LinkedHashMap<>();
            m.put("item", item);
            m.put("done", String.valueOf("true".equals(x.get("done"))));
            if (x.get("by") != null) m.put("by", trim(x.get("by"), 100));
            list.add(m);
            if (list.size() >= 40) break;
        }
        v.setChecklist(list);
        v.setUpdatedAt(LocalDateTime.now());
        v.setUpdatedBy(u.getUsername());
        visits.save(v);
        audit.logAs(u.getUsername(), "VISIT_PLAN", o.getCompany().getName());
        return v;
    }

    // ------------------------------------------------------------------ the company's side

    /** The company sees its own travel details, who will receive them, and the room schedule (no student data). */
    public Map<String, Object> visitForRecruiter(Opportunity o) {
        DriveVisit v = visitFor(o);
        Map<String, Object> m = new LinkedHashMap<>();
        Map<String, Object> mine = new LinkedHashMap<>();
        mine.put("teamSize", v.getTeamSize());
        mine.put("teamMembers", v.getTeamMembers());
        mine.put("arrivalAt", v.getArrivalAt());
        mine.put("departureAt", v.getDepartureAt());
        mine.put("travelMode", v.getTravelMode());
        mine.put("travelDetails", v.getTravelDetails());
        mine.put("pickupNeeded", v.isPickupNeeded());
        mine.put("stayNeeded", v.isStayNeeded());
        mine.put("stayNights", v.getStayNights());
        mine.put("meals", v.getMeals());
        mine.put("dietaryNotes", v.getDietaryNotes());
        mine.put("equipment", v.getEquipment());
        m.put("visit", mine);
        Map<String, Object> college = new LinkedHashMap<>();
        college.put("pickupPoint", v.getPickupPoint());
        college.put("stayAt", v.getStayAt());
        college.put("facultyHost", v.getFacultyHost());
        college.put("hostPhone", v.getHostPhone());
        m.put("college", college);
        Map<Long, Venue> vmap = venues.findAll().stream().collect(Collectors.toMap(Venue::getId, x -> x));
        m.put("schedule", bookings.findByOpportunityIdOrderByStartsAtAsc(o.getId()).stream().map(b -> {
            Venue x = vmap.get(b.getVenueId());
            return Map.of("purpose", b.getPurpose(), "startsAt", b.getStartsAt(), "endsAt", b.getEndsAt(), "venue", x == null ? "" : label(x));
        }).toList());
        m.put("panels", panels.findByOpportunityIdOrderByNameAsc(o.getId()).stream().map(p -> {
            Venue x = p.getVenueId() == null ? null : vmap.get(p.getVenueId());
            Map<String, Object> pm = new LinkedHashMap<>();
            pm.put("name", p.getName());
            pm.put("round", p.getRound());
            pm.put("venue", x == null ? null : label(x));
            pm.put("startsAt", p.getStartsAt());
            pm.put("interviewers", p.getInterviewers());
            return pm;
        }).toList());
        return m;
    }

    @Transactional
    public Map<String, Object> saveVisitByRecruiter(Opportunity o, DriveVisit in, User u) {
        DriveVisit v = visitFor(o);
        if (in.getDepartureAt() != null && in.getArrivalAt() != null && in.getDepartureAt().isBefore(in.getArrivalAt())) throw bad("Departure is before arrival");
        companyPart(v, in);
        v.setRecruiterUpdatedAt(LocalDateTime.now());
        visits.save(v);
        audit.logAs(u.getUsername(), "VISIT_DETAILS_BY_COMPANY", o.getCompany().getName());
        return visitForRecruiter(o);
    }

    /** Lets a recruiter name their interviewers on a panel the placement cell created. */
    @Transactional
    public void setInterviewers(Opportunity o, Long panelId, String interviewers, User u) {
        InterviewPanel p = panels.findById(panelId).filter(x -> x.getOpportunityId().equals(o.getId())).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        p.setInterviewers(trim(interviewers, 1000));
        panels.save(p);
        audit.logAs(u.getUsername(), "PANEL_INTERVIEWERS_BY_COMPANY", p.getName() + " " + o.getCompany().getName());
    }
}
