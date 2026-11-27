package com.pccoe.placement.web;

import com.pccoe.placement.model.*;
import com.pccoe.placement.repo.NotificationRepository;
import com.pccoe.placement.repo.PlacementRepository;
import com.pccoe.placement.security.CurrentUser;
import com.pccoe.placement.service.*;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.*;

@RestController
@RequestMapping("/api/student")
public class StudentController {
    private final CurrentUser current;
    private final OpportunityService opportunities;
    private final ApplicationService applications;
    private final DocumentService documents;
    private final NotificationRepository notifications;
    private final PlacementRepository placements;

    public StudentController(CurrentUser current, OpportunityService opportunities, ApplicationService applications,
                             DocumentService documents, NotificationRepository notifications, PlacementRepository placements) {
        this.current = current;
        this.opportunities = opportunities;
        this.applications = applications;
        this.documents = documents;
        this.notifications = notifications;
        this.placements = placements;
    }

    @GetMapping("/profile")
    public Student profile() {
        return current.student();
    }

    @GetMapping("/dashboard")
    public Map<String, Object> dashboard() {
        Student s = current.student();
        List<Map<String, Object>> all = opportunities.listForStudent(s, false);
        List<Map<String, Object>> apps = applications.forStudent(s);
        LocalDateTime now = LocalDateTime.now();

        Map<String, Object> stats = new LinkedHashMap<>();
        stats.put("totalOpportunities", all.stream().filter(m -> !"CLOSED".equals(m.get("displayStatus"))).count());
        stats.put("eligibleOpportunities", all.stream().filter(m -> Boolean.TRUE.equals(m.get("eligible"))
                && !"CLOSED".equals(m.get("displayStatus"))).count());
        stats.put("applied", apps.size());
        stats.put("testsScheduled", apps.stream().filter(a -> a.get("testDate") != null
                && ((LocalDateTime) a.get("testDate")).isAfter(now) && active(a)).count());
        stats.put("interviewsScheduled", apps.stream().filter(a -> a.get("interviewDate") != null
                && ((LocalDateTime) a.get("interviewDate")).isAfter(now) && active(a)).count());
        stats.put("selected", apps.stream().filter(a -> a.get("status") == Enums.ApplicationStatus.SELECTED
                || a.get("status") == Enums.ApplicationStatus.JOINED).count());
        stats.put("placed", placements.findByStudent_IdOrderByCreatedAtDesc(s.getId()).size());

        List<OpportunityService.CalendarEvent> upcoming = opportunities.calendarFor(s).stream()
                .filter(e -> LocalDateTime.parse(e.date()).isAfter(now)).limit(8).toList();

        List<Map<String, Object>> closingSoon = all.stream()
                .filter(m -> Boolean.TRUE.equals(m.get("eligible")) && m.get("application") == null
                        && "CLOSING_SOON".equals(m.get("displayStatus"))).toList();

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("student", s);
        out.put("stats", stats);
        out.put("upcoming", upcoming);
        out.put("closingSoon", closingSoon);
        out.put("recentApplications", apps.stream().limit(5).toList());
        out.put("unreadNotifications", notifications.countByStudentIdAndReadFlagFalse(s.getId()));
        return out;
    }

    private static boolean active(Map<String, Object> a) {
        Object st = a.get("status");
        return st != Enums.ApplicationStatus.REJECTED;
    }

    @GetMapping("/opportunities")
    public List<Map<String, Object>> opportunities(@RequestParam(defaultValue = "false") boolean internships,
                                                   @RequestParam(required = false) String q) {
        Student s = current.student();
        List<Map<String, Object>> list = opportunities.listForStudent(s, internships);
        if (q != null && !q.isBlank()) {
            NaturalSearch.Query query = NaturalSearch.parse(q);
            list = list.stream().filter(m -> NaturalSearch.matches(query, (Opportunity) m.get("opportunity"))).toList();
        }
        return list;
    }

    @GetMapping("/search/parse")
    public NaturalSearch.Query parse(@RequestParam String q) {
        return NaturalSearch.parse(q);
    }

    @GetMapping("/opportunities/{id}")
    public Map<String, Object> opportunity(@PathVariable Long id) {
        return opportunities.detailForStudent(current.student(), id);
    }

    public record ApplyRequest(Long resumeId, Map<String, String> answers) {}

    @PostMapping("/opportunities/{id}/apply")
    public Map<String, Object> apply(@PathVariable Long id, @RequestBody(required = false) ApplyRequest req) {
        Student s = current.student();
        applications.apply(s, id, req == null ? null : req.resumeId(), req == null ? null : req.answers());
        return opportunities.detailForStudent(s, id);
    }

    @GetMapping("/applications")
    public List<Map<String, Object>> applications() {
        return applications.forStudent(current.student());
    }

    @GetMapping("/calendar")
    public List<OpportunityService.CalendarEvent> calendar() {
        return opportunities.calendarFor(current.student());
    }

    @GetMapping("/placements")
    public List<Placement> placements() {
        return placements.findByStudent_IdOrderByCreatedAtDesc(current.student().getId());
    }

    // ---------------- documents

    @GetMapping("/documents")
    public List<StudentDocument> documents() {
        return documents.list(current.student());
    }

    @PostMapping(value = "/documents", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public StudentDocument upload(@RequestParam("file") MultipartFile file,
                                  @RequestParam(defaultValue = "OTHER") Enums.DocumentCategory category,
                                  @RequestParam(required = false) String docType,
                                  @RequestParam(required = false) String label) {
        return documents.upload(current.student(), file, category, docType, label);
    }

    @PutMapping(value = "/documents/{id}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public StudentDocument replace(@PathVariable Long id, @RequestParam("file") MultipartFile file) {
        return documents.replace(current.student(), id, file);
    }

    @DeleteMapping("/documents/{id}")
    public Map<String, Object> delete(@PathVariable Long id) {
        documents.delete(current.student(), id);
        return Map.of("deleted", id);
    }

    @PostMapping("/documents/{id}/default")
    public StudentDocument makeDefault(@PathVariable Long id) {
        return documents.setDefault(current.student(), id);
    }

    @GetMapping("/documents/{id}/download")
    public ResponseEntity<byte[]> download(@PathVariable Long id, @RequestParam(defaultValue = "false") boolean inline) {
        StudentDocument d = documents.own(current.student(), id);
        return fileResponse(d, documents.read(d), inline);
    }

    static ResponseEntity<byte[]> fileResponse(StudentDocument d, byte[] bytes, boolean inline) {
        return fileResponse(d.getFileName(), d.getContentType(), bytes, inline);
    }

    static ResponseEntity<byte[]> fileResponse(String fileName, String contentType, byte[] bytes, boolean inline) {
        ContentDisposition cd = (inline ? ContentDisposition.inline() : ContentDisposition.attachment())
                .filename(fileName, StandardCharsets.UTF_8).build();
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, cd.toString())
                .header("X-Content-Type-Options", "nosniff")
                .header(HttpHeaders.CACHE_CONTROL, "private, no-store")
                .contentType(MediaType.parseMediaType(contentType == null ? "application/octet-stream" : contentType))
                .body(bytes);
    }

    // ---------------- match score and suggestions

    @org.springframework.beans.factory.annotation.Autowired
    private com.pccoe.placement.service.MatchService matchService;

    @GetMapping("/opportunities/{id}/match")
    public com.pccoe.placement.service.MatchService.Match match(@PathVariable Long id) {
        Student s = current.student();
        opportunities.detailForStudent(s, id);   // same visibility rules as the detail page
        return matchService.match(s, opportunities.get(id));
    }

    @GetMapping("/suggestions")
    public List<Map<String, Object>> suggestions() { return matchService.suggestions(current.student(), 6); }

    // ---------------- push and notification settings

    @org.springframework.beans.factory.annotation.Autowired
    private com.pccoe.placement.notify.PushService pushService;
    @org.springframework.beans.factory.annotation.Autowired
    private com.pccoe.placement.service.NotificationService notificationService;
    @org.springframework.beans.factory.annotation.Autowired
    private com.pccoe.placement.notify.WhatsAppSender whatsAppSender;

    public record PushKeys(String p256dh, String auth) {}
    public record PushSubscribe(String endpoint, PushKeys keys) {}

    @PostMapping("/push/subscribe")
    public Map<String, Object> pushSubscribe(@RequestBody PushSubscribe r, @RequestHeader(value = "User-Agent", required = false) String ua) {
        Student s = current.student();
        pushService.subscribe(s, r.endpoint(), r.keys() == null ? null : r.keys().p256dh(), r.keys() == null ? null : r.keys().auth(), ua);
        return Map.of("devices", pushService.devices(s));
    }

    public record Endpoint(String endpoint) {}

    @PostMapping("/push/unsubscribe")
    public Map<String, Object> pushUnsubscribe(@RequestBody Endpoint r) {
        Student s = current.student();
        pushService.unsubscribe(s, r.endpoint());
        return Map.of("devices", pushService.devices(s));
    }

    @PostMapping("/push/test")
    public Map<String, Object> pushTest() {
        Student s = current.student();
        return Map.of("delivered", pushService.sendNow(s.getId(), "Notifications are on", "You'll get placement updates on this device.", "/notifications"));
    }

    @org.springframework.beans.factory.annotation.Value("${app.mail.digest-time:07:30}")
    private String digestTime;

    @GetMapping("/notification-settings")
    public Map<String, Object> notificationSettings() {
        Student s = current.student();
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("preferences", notificationService.preferences(s));
        m.put("devices", pushService.devices(s));
        m.put("email", s.notificationEmail());
        m.put("groups", com.pccoe.placement.model.NotificationPreference.GROUPS);
        m.put("alwaysOn", com.pccoe.placement.model.NotificationPreference.ALWAYS_ON);
        m.put("whatsappAvailable", whatsAppSender.isEnabled());
        m.put("mobile", s.getMobile());
        m.put("digestTime", digestTime);
        m.put("digestGroups", com.pccoe.placement.model.NotificationPreference.DIGESTIBLE);
        return m;
    }

    @PutMapping("/notification-settings")
    public com.pccoe.placement.model.NotificationPreference saveNotificationSettings(@RequestBody com.pccoe.placement.model.NotificationPreference p) {
        return notificationService.savePreferences(current.student(), p);
    }

    // ---------------- drive day

    @org.springframework.beans.factory.annotation.Autowired
    private com.pccoe.placement.service.DriveDayService driveDay;

    @GetMapping("/applications/{id}/pass")
    public Map<String, Object> drivePass(@PathVariable Long id) { return driveDay.pass(current.student(), id); }

    @GetMapping("/applications/{id}/slots")
    public Map<String, Object> slots(@PathVariable Long id) { return driveDay.slotsForStudent(current.student(), id); }

    public record SlotChoice(Long slotId) {}

    @PostMapping("/applications/{id}/slot")
    public Map<String, Object> bookSlot(@PathVariable Long id, @RequestBody SlotChoice c) { return driveDay.book(current.student(), id, c.slotId()); }

    // ---------------- resume profile

    @org.springframework.beans.factory.annotation.Autowired
    private com.pccoe.placement.service.ProfileBuilderService profileBuilder;

    @GetMapping("/resume-profile")
    public Map<String, Object> resumeProfile() {
        return profileBuilder.view(current.student());
    }

    @PutMapping("/resume-profile")
    public Map<String, Object> saveResumeProfile(@RequestBody com.pccoe.placement.model.StudentProfile p) {
        return profileBuilder.save(current.student(), p);
    }

    // ---------------- offers

    @org.springframework.beans.factory.annotation.Autowired
    private com.pccoe.placement.service.OfferService offerService;
    @org.springframework.beans.factory.annotation.Autowired
    private com.pccoe.placement.service.PolicyService policyService;

    @GetMapping("/offers")
    public Map<String, Object> offers() {
        Student s = current.student();
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("offers", offerService.forStudent(s));
        m.put("policy", policyService.get());
        var st = policyService.standing(s);
        m.put("debarment", st.debarment());
        m.put("highestHeld", st.highestHeld() == null ? null : Map.of("tier", st.highestHeld().getTier(), "company", st.highestHeld().getCompanyName(), "status", st.highestHeld().getStatus()));
        m.put("acceptedCount", st.acceptedCount());
        return m;
    }

    @PostMapping("/offers/{id}/accept")
    public com.pccoe.placement.model.Offer acceptOffer(@PathVariable Long id) {
        return offerService.accept(current.student(), id);
    }

    public record DeclineRequest(String reason) {}

    @PostMapping("/offers/{id}/decline")
    public com.pccoe.placement.model.Offer declineOffer(@PathVariable Long id, @RequestBody(required = false) DeclineRequest r) {
        return offerService.decline(current.student(), id, r == null ? null : r.reason());
    }

    @GetMapping("/offers/{id}/letter")
    public ResponseEntity<byte[]> offerLetter(@PathVariable Long id, @RequestParam(defaultValue = "false") boolean inline) {
        var o = offerService.own(current.student(), id);
        return fileResponse(o.getLetterFileName(), o.getLetterContentType(), offerService.letter(o), inline);
    }

    // ---------------- notifications

    @GetMapping("/notifications")
    public Map<String, Object> notifications() {
        Student s = current.student();
        String lang = com.pccoe.placement.i18n.Messages.lang(s.getLanguage());
        List<Map<String, Object>> items = new ArrayList<>();
        for (var n : notifications.findTop100ByStudentIdOrderByCreatedAtDesc(s.getId())) {
            String[] tm = n.localized(lang);   // automatic messages in the student's language; staff-typed text as written
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", n.getId());
            m.put("type", n.getType());
            m.put("title", tm[0]);
            m.put("message", tm[1]);
            m.put("link", n.getLink());
            m.put("readFlag", n.isReadFlag());
            m.put("createdAt", n.getCreatedAt());
            items.add(m);
        }
        return Map.of("items", items, "unread", notifications.countByStudentIdAndReadFlagFalse(s.getId()));
    }

    @org.springframework.beans.factory.annotation.Autowired
    private com.pccoe.placement.repo.StudentRepository students;

    public record Language(String language) {}

    /** The student's portal language (en, mr, hi): screens, emails, phone notifications. */
    @PutMapping("/language")
    @Transactional
    public Map<String, Object> language(@RequestBody Language l) {
        if (l == null || l.language() == null || !com.pccoe.placement.i18n.Messages.LANGUAGES.contains(l.language()))
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.BAD_REQUEST, "Language must be en, mr or hi");
        Student s = current.student();
        s.setLanguage(l.language());
        students.save(s);
        return Map.of("language", l.language());
    }

    @PostMapping("/notifications/{id}/read")
    @Transactional
    public Map<String, Object> read(@PathVariable Long id) {
        notifications.findByIdAndStudentId(id, current.student().getId()).ifPresent(n -> {
            n.setReadFlag(true);
            notifications.save(n);
        });
        return Map.of("ok", true);
    }

    @PostMapping("/notifications/read-all")
    @Transactional
    public Map<String, Object> readAll() {
        List<Notification> list = notifications.findByStudentIdAndReadFlagFalse(current.student().getId());
        list.forEach(n -> n.setReadFlag(true));
        notifications.saveAll(list);
        return Map.of("ok", true, "count", list.size());
    }
}
