package com.pccoe.placement.service;

import com.pccoe.placement.i18n.LocalizedText;
import com.pccoe.placement.i18n.Msg;
import com.pccoe.placement.model.*;
import com.pccoe.placement.repo.ApplicationRepository;
import com.pccoe.placement.repo.InterviewSlotRepository;
import com.pccoe.placement.repo.OpportunityRepository;
import com.pccoe.placement.security.JwtService;
import io.jsonwebtoken.Claims;
import org.springframework.http.HttpStatus;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Stream;

/** Drive day: signed QR passes and check-in, interview slot booking, and the live status line students see. */
@Service
public class DriveDayService {
    static final String PASS = "checkin";
    private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("d MMM, h:mm a");
    private static final Set<Enums.ApplicationStatus> CLOSED = EnumSet.of(Enums.ApplicationStatus.REJECTED);

    private final ApplicationRepository applications;
    private final OpportunityRepository opportunities;
    private final InterviewSlotRepository slots;
    private final JwtService jwt;
    private final NotificationService notifications;
    private final AuditService audit;

    public DriveDayService(ApplicationRepository applications, OpportunityRepository opportunities, InterviewSlotRepository slots,
                           JwtService jwt, NotificationService notifications, AuditService audit) {
        this.applications = applications;
        this.opportunities = opportunities;
        this.slots = slots;
        this.jwt = jwt;
        this.notifications = notifications;
        this.audit = audit;
    }

    private Application ownApplication(Student s, Long id) {
        Application a = applications.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (!a.getStudent().getId().equals(s.getId())) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return a;
    }

    // ------------------------------------------------------------------ QR pass and check-in

    /** A signed pass (valid until a day after the drive's last scheduled event) the student shows at the venue. */
    public Map<String, Object> pass(Student s, Long applicationId) {
        Application a = ownApplication(s, applicationId);
        if (CLOSED.contains(a.getStatus())) throw new ResponseStatusException(HttpStatus.CONFLICT, "This application is closed");
        Opportunity o = a.getOpportunity();
        LocalDateTime last = Stream.of(o.getDriveDate(), o.getAptitudeTestDate(), o.getTechnicalTestDate(), o.getGroupDiscussionDate(),
                o.getTechnicalInterviewDate(), o.getHrInterviewDate(), o.getPresentationDate()).filter(Objects::nonNull).max(Comparator.naturalOrder())
                .orElse(LocalDateTime.now().plusDays(14));
        LocalDateTime until = last.plusDays(1).isAfter(LocalDateTime.now()) ? last.plusDays(1) : LocalDateTime.now().plusDays(1);
        long minutes = Math.max(60, Duration.between(LocalDateTime.now(), until).toMinutes());
        String token = jwt.issue(a.getId(), s.getPrn(), "STUDENT", Math.min(minutes, 60L * 24 * 60), PASS);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("token", token);
        m.put("validUntil", until);
        m.put("checkedInAt", a.getCheckedInAt());
        return m;
    }

    @Transactional
    public Map<String, Object> checkIn(String token, User staff) {
        Claims c;
        try { c = jwt.parse(token == null ? "" : token.trim()); }
        catch (Exception e) { throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "This QR pass is not valid or has expired"); }
        if (!PASS.equals(c.get("purpose", String.class))) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "This QR code is not a PlaceHub drive pass");
        Application a = applications.findById(Long.valueOf(c.getSubject())).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Registration not found"));
        return mark(a, staff, "QR");
    }

    @Transactional
    public Map<String, Object> checkInManual(Long opportunityId, String prn, User staff) {
        Application a = applications.findByOpportunityIdOrderByAppliedAtAsc(opportunityId).stream()
                .filter(x -> x.getStudent().getPrn().equalsIgnoreCase(prn == null ? "" : prn.trim())).findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, prn + " did not register for this drive"));
        return mark(a, staff, "PRN");
    }

    /** Why this staff member may not check this student in, or null when they may. */
    private static String notAllowed(User staff, Student s) {
        if (staff.getCollege() != null && !staff.getCollege().isBlank() && !staff.getCollege().equalsIgnoreCase(String.valueOf(s.getCollege())))
            return s.getName() + " is from " + s.getCollege() + ". Ask that college's placement cell.";
        if (staff.getRole() == Enums.Role.COORDINATOR && !Objects.equals(staff.getDepartment(), s.getDepartment()))
            return s.getName() + " is from " + s.getDepartment() + ". Ask that department's coordinator or the placement cell.";
        return null;
    }

    private Map<String, Object> mark(Application a, User staff, String how) { return mark(a, staff, how, LocalDateTime.now()); }

    private Map<String, Object> mark(Application a, User staff, String how, LocalDateTime when) {
        Student s = a.getStudent();
        String no = notAllowed(staff, s);
        if (no != null) throw new ResponseStatusException(HttpStatus.FORBIDDEN, no);
        boolean already = a.getCheckedInAt() != null;
        if (!already) {
            a.setCheckedInAt(when);
            a.setCheckedInBy(staff.getUsername());
            a.setAppeared(true);
            a.setUpdatedAt(LocalDateTime.now());
            applications.save(a);
            audit.logAs(staff.getUsername(), "CHECKIN", s.getPrn() + " @ " + a.getOpportunity().getCompany().getName() + " (" + how + ")");
        }
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("alreadyCheckedIn", already);
        m.put("checkedInAt", a.getCheckedInAt());
        m.put("checkedInBy", a.getCheckedInBy());
        m.put("status", a.getStatus());
        m.put("rejected", CLOSED.contains(a.getStatus()));
        m.put("student", Map.of("name", s.getName(), "prn", s.getPrn(), "department", s.getDepartment(), "college", String.valueOf(s.getCollege()),
                "photoUrl", s.getPhotoUrl() == null ? "" : s.getPhotoUrl()));
        m.put("drive", Map.of("id", a.getOpportunity().getId(), "company", a.getOpportunity().getCompany().getName(), "role", a.getOpportunity().getRole()));
        m.put("slot", a.getSlotId() == null ? null : slots.findById(a.getSlotId()).orElse(null));
        return m;
    }

    // ------------------------------------------------------------------ offline check-in

    /**
     * Everything a scanner phone needs to keep checking students in without internet: the drive's registered students
     * this staff member may check in (application id, PRN, name, branch, current status, slot). The phone reads the
     * application id from a pass without the server; the signature is checked when the scans are uploaded.
     */
    public Map<String, Object> roster(Long opportunityId, User staff) {
        Opportunity o = opportunities.findById(opportunityId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        Map<Long, InterviewSlot> slotById = new HashMap<>();
        slots.findByOpportunityIdOrderByStartsAtAsc(opportunityId).forEach(x -> slotById.put(x.getId(), x));
        List<Map<String, Object>> list = new ArrayList<>();
        for (Application a : applications.findByOpportunityIdOrderByAppliedAtAsc(opportunityId)) {
            Student s = a.getStudent();
            if (notAllowed(staff, s) != null) continue;
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("applicationId", a.getId());
            m.put("prn", s.getPrn());
            m.put("name", s.getName());
            m.put("department", s.getDepartment());
            m.put("status", a.getStatus());
            m.put("rejected", CLOSED.contains(a.getStatus()));
            m.put("checkedInAt", a.getCheckedInAt());
            InterviewSlot sl = a.getSlotId() == null ? null : slotById.get(a.getSlotId());
            if (sl != null) m.put("slot", Map.of("startsAt", sl.getStartsAt(), "venue", sl.getVenue() == null ? "" : sl.getVenue()));
            list.add(m);
        }
        audit.logAs(staff.getUsername(), "CHECKIN_ROSTER", o.getCompany().getName() + ": " + list.size() + " students downloaded for offline check-in");
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("drive", Map.of("id", o.getId(), "company", o.getCompany().getName(), "role", o.getRole()));
        out.put("downloadedAt", LocalDateTime.now());
        out.put("students", list);
        return out;
    }

    public record OfflineScan(String clientId, Long opportunityId, String token, String prn, java.time.Instant scannedAt) {}

    /**
     * Uploads check-ins recorded while offline. Each scan is judged on its own: the pass signature is verified now,
     * the time of the scan is kept (unless the phone's clock is clearly wrong), and uploading the same scan twice is harmless.
     */
    @Transactional
    public List<Map<String, Object>> sync(List<OfflineScan> scans, User staff) {
        if (scans == null) return List.of();
        if (scans.size() > 500) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Upload at most 500 check-ins at a time");
        LocalDateTime now = LocalDateTime.now();
        List<Map<String, Object>> out = new ArrayList<>();
        for (OfflineScan x : scans) {
            Map<String, Object> r = new LinkedHashMap<>();
            r.put("clientId", x.clientId());
            try {
                Application a;
                String how;
                if (x.token() != null && !x.token().isBlank()) {
                    Claims c;
                    try { c = jwt.parse(x.token().trim()); }
                    catch (io.jsonwebtoken.ExpiredJwtException e) {
                        // A pass that expired after it was scanned offline still counts; one forged or for another purpose never does.
                        if (x.scannedAt() == null || e.getClaims().getExpiration().toInstant().isBefore(x.scannedAt())) throw bad("This QR pass had expired when it was scanned");
                        c = e.getClaims();
                    } catch (Exception e) { throw bad("This QR pass is not genuine. Check this student's registration by hand."); }
                    if (!PASS.equals(c.get("purpose", String.class))) throw bad("This QR code is not a PlaceHub drive pass");
                    a = applications.findById(Long.valueOf(c.getSubject())).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Registration not found"));
                    how = "QR, offline";
                } else {
                    String prn = x.prn() == null ? "" : x.prn().trim();
                    a = applications.findByOpportunityIdOrderByAppliedAtAsc(x.opportunityId() == null ? -1L : x.opportunityId()).stream()
                            .filter(y -> y.getStudent().getPrn().equalsIgnoreCase(prn)).findFirst()
                            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, prn + " did not register for this drive"));
                    how = "PRN, offline";
                }
                LocalDateTime when = x.scannedAt() == null ? now : LocalDateTime.ofInstant(x.scannedAt(), java.time.ZoneId.systemDefault());
                if (when.isAfter(now.plusMinutes(5)) || when.isBefore(now.minusDays(3))) when = now;   // phone clock was wrong
                Map<String, Object> m = mark(a, staff, how, when);
                r.put("ok", true);
                r.putAll(m);
            } catch (ResponseStatusException e) {
                r.put("ok", false);
                r.put("error", e.getReason());
            }
            out.add(r);
        }
        return out;
    }

    /** Drives worth checking in for: published or closed, with registrations. */
    public List<Map<String, Object>> drives(User staff) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (Opportunity o : opportunities.findAllByOrderByCreatedAtDesc()) {
            if (o.getStatus() != Enums.OpportunityStatus.PUBLISHED && o.getStatus() != Enums.OpportunityStatus.CLOSED) continue;
            List<Application> apps = applications.findByOpportunityIdOrderByAppliedAtAsc(o.getId()).stream()
                    .filter(a -> staff.getRole() != Enums.Role.COORDINATOR || Objects.equals(staff.getDepartment(), a.getStudent().getDepartment())).toList();
            if (apps.isEmpty()) continue;
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", o.getId());
            m.put("company", o.getCompany().getName());
            m.put("role", o.getRole());
            m.put("driveDate", o.getDriveDate());
            m.put("liveStatus", o.getLiveStatus());
            m.put("registered", apps.stream().filter(a -> !CLOSED.contains(a.getStatus())).count());
            m.put("checkedIn", apps.stream().filter(a -> a.getCheckedInAt() != null).count());
            out.add(m);
        }
        return out;
    }

    // ------------------------------------------------------------------ live status

    @Transactional
    public Opportunity setLiveStatus(Long opportunityId, String status, boolean notify, User staff) {
        Opportunity o = opportunities.findById(opportunityId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        String s = status == null || status.isBlank() ? null : status.trim().length() > 300 ? status.trim().substring(0, 300) : status.trim();
        o.setLiveStatus(s);
        o.setLiveStatusAt(s == null ? null : LocalDateTime.now());
        opportunities.save(o);
        if (s != null && notify) {
            List<Student> who = applications.findByOpportunityIdOrderByAppliedAtAsc(o.getId()).stream()
                    .filter(a -> !CLOSED.contains(a.getStatus())).map(Application::getStudent).toList();
            notifications.notifyAll(who, Enums.NotificationType.ANNOUNCEMENT,
                    LocalizedText.of(Msg.of("live.title", "company", o.getCompany().getName(), "status", s), Msg.of("live.body", "role", o.getRole())), "/applications");
        }
        audit.logAs(staff.getUsername(), "LIVE_STATUS", o.getCompany().getName() + ": " + s);
        return o;
    }

    // ------------------------------------------------------------------ interview slots

    public record SlotBatch(Enums.ApplicationStatus round, LocalDateTime start, int minutes, int count, int capacity, String venue) {}

    @Transactional
    public List<InterviewSlot> createSlots(Long opportunityId, SlotBatch b, User staff) {
        Opportunity o = opportunities.findById(opportunityId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (b.round() == null || b.start() == null) throw bad("Choose the round and the first slot's start time");
        if (b.minutes() < 5 || b.minutes() > 240 || b.count() < 1 || b.count() > 60 || b.capacity() < 1 || b.capacity() > 100)
            throw bad("Slots must be 5-240 minutes long, 1-60 slots, 1-100 students each");
        List<InterviewSlot> out = new ArrayList<>();
        for (int i = 0; i < b.count(); i++) {
            InterviewSlot s = new InterviewSlot();
            s.setOpportunityId(o.getId());
            s.setRound(b.round());
            s.setStartsAt(b.start().plusMinutes((long) i * b.minutes()));
            s.setEndsAt(s.getStartsAt().plusMinutes(b.minutes()));
            s.setVenue(b.venue() == null ? null : b.venue().trim());
            s.setCapacity(b.capacity());
            out.add(slots.save(s));
        }
        audit.logAs(staff.getUsername(), "SLOTS_CREATED", o.getCompany().getName() + ": " + b.count() + " x " + b.minutes() + " min, " + b.round());
        return out;
    }

    public List<Map<String, Object>> slotsWithBookings(Long opportunityId) {
        Map<Long, List<Map<String, Object>>> who = new HashMap<>();
        for (Application a : applications.findByOpportunityIdOrderByAppliedAtAsc(opportunityId))
            if (a.getSlotId() != null) who.computeIfAbsent(a.getSlotId(), k -> new ArrayList<>())
                    .add(Map.of("applicationId", a.getId(), "name", a.getStudent().getName(), "prn", a.getStudent().getPrn(), "checkedIn", a.getCheckedInAt() != null));
        List<Map<String, Object>> out = new ArrayList<>();
        for (InterviewSlot s : slots.findByOpportunityIdOrderByStartsAtAsc(opportunityId)) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("slot", s);
            m.put("students", who.getOrDefault(s.getId(), List.of()));
            out.add(m);
        }
        return out;
    }

    /** Deletes a slot; anyone booked into it is told to pick another. */
    @Transactional
    public void deleteSlot(Long slotId, User staff) {
        InterviewSlot s = slots.findById(slotId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        for (Application a : applications.findByOpportunityIdOrderByAppliedAtAsc(s.getOpportunityId())) {
            if (!slotId.equals(a.getSlotId())) continue;
            a.setSlotId(null);
            applications.save(a);
            notifications.notify(a.getStudent(), Enums.NotificationType.INTERVIEW_SCHEDULED,
                    LocalizedText.of(Msg.of("slot.cancelled.title", "company", a.getOpportunity().getCompany().getName()),
                            Msg.of("slot.cancelled.body", "start", s.getStartsAt().truncatedTo(java.time.temporal.ChronoUnit.MINUTES).toString())), "/applications");
        }
        slots.delete(s);
        audit.logAs(staff.getUsername(), "SLOT_DELETED", "#" + slotId);
    }

    public Map<String, Object> slotsForStudent(Student st, Long applicationId) {
        Application a = ownApplication(st, applicationId);
        List<InterviewSlot> open = slots.findByOpportunityIdOrderByStartsAtAsc(a.getOpportunity().getId()).stream()
                .filter(s -> s.getRound() == a.getStatus() || s.getId().equals(a.getSlotId())).toList();
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("slots", open);
        m.put("bookedSlotId", a.getSlotId());
        m.put("changeCutoffMinutes", 60);
        return m;
    }

    @Transactional
    public Map<String, Object> book(Student st, Long applicationId, Long slotId) {
        Application a = ownApplication(st, applicationId);
        InterviewSlot s = slots.findById(slotId).orElseThrow(() -> bad("Slot not found"));
        if (!s.getOpportunityId().equals(a.getOpportunity().getId())) throw bad("Slot not found");
        if (s.getRound() != a.getStatus()) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "These slots are for students in the " + s.getRound().name().replace('_', ' ').toLowerCase() + " round");
        if (s.getStartsAt().minusMinutes(60).isBefore(LocalDateTime.now())) throw new ResponseStatusException(HttpStatus.CONFLICT, "Slots close an hour before they start");
        if (slotId.equals(a.getSlotId())) return slotsForStudent(st, applicationId);
        if (a.getSlotId() != null) {
            InterviewSlot old = slots.findById(a.getSlotId()).orElse(null);
            if (old != null) {
                if (old.getStartsAt().minusMinutes(60).isBefore(LocalDateTime.now())) throw new ResponseStatusException(HttpStatus.CONFLICT, "Your current slot starts within an hour and can't be changed");
                old.setBooked(Math.max(0, old.getBooked() - 1));
                slots.save(old);
            }
        }
        if (s.isFull()) throw new ResponseStatusException(HttpStatus.CONFLICT, "That slot just filled up. Pick another.");
        s.setBooked(s.getBooked() + 1);
        try { slots.saveAndFlush(s); }
        catch (ObjectOptimisticLockingFailureException e) { throw new ResponseStatusException(HttpStatus.CONFLICT, "That slot just filled up. Pick another."); }
        a.setSlotId(s.getId());
        applications.save(a);
        audit.logAs(st.getPrn(), "SLOT_BOOKED", a.getOpportunity().getCompany().getName() + " " + s.getStartsAt());
        return slotsForStudent(st, applicationId);
    }

    private static ResponseStatusException bad(String m) { return new ResponseStatusException(HttpStatus.BAD_REQUEST, m); }
}
