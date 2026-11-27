package com.pccoe.placement.web;

import com.pccoe.placement.importing.ExtractedNotice;
import com.pccoe.placement.importing.ImportService;
import com.pccoe.placement.importing.ImportService.IngestResult;
import com.pccoe.placement.model.*;
import com.pccoe.placement.repo.*;
import com.pccoe.placement.service.*;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.*;

@RestController
@RequestMapping("/api/admin")
public class AdminController {
    private final CompanyRepository companies;
    private final OpportunityRepository opportunityRepo;
    private final OpportunityService opportunities;
    private final ApplicationRepository applicationRepo;
    private final ApplicationService applications;
    private final StudentRepository students;
    private final PlacementRepository placementRepo;
    private final PlacementService placements;
    private final DocumentRepository documentRepo;
    private final DocumentService documents;
    private final ImportService imports;
    private final NotificationService notifications;
    private final SettingsService settings;
    private final StorageService storage;
    private final AuditService audit;
    @org.springframework.beans.factory.annotation.Autowired
    private com.pccoe.placement.importing.MailboxService mailbox;

    public AdminController(CompanyRepository companies, OpportunityRepository opportunityRepo, OpportunityService opportunities,
                           ApplicationRepository applicationRepo, ApplicationService applications, StudentRepository students,
                           PlacementRepository placementRepo, PlacementService placements, DocumentRepository documentRepo,
                           DocumentService documents, ImportService imports, NotificationService notifications,
                           SettingsService settings, StorageService storage, AuditService audit) {
        this.companies = companies;
        this.opportunityRepo = opportunityRepo;
        this.opportunities = opportunities;
        this.applicationRepo = applicationRepo;
        this.applications = applications;
        this.students = students;
        this.placementRepo = placementRepo;
        this.placements = placements;
        this.documentRepo = documentRepo;
        this.documents = documents;
        this.imports = imports;
        this.notifications = notifications;
        this.settings = settings;
        this.storage = storage;
        this.audit = audit;
    }

    // ------------------------------------------------------------------ dashboard
    @GetMapping("/dashboard")
    public Map<String, Object> dashboard() {
        LocalDateTime now = LocalDateTime.now();
        List<Opportunity> all = opportunityRepo.findAll();
        List<Application> apps = applicationRepo.findAll().stream().filter(a -> scope.allows(a.getStudent())).toList();
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("collegeScope", scope.college());
        m.put("totalOpportunities", all.size());
        m.put("activeOpportunities", all.stream().filter(o -> o.getStatus() == Enums.OpportunityStatus.PUBLISHED
                && (o.getRegistrationDeadline() == null || o.getRegistrationDeadline().isAfter(now))).count());
        m.put("drafts", all.stream().filter(o -> o.getStatus() == Enums.OpportunityStatus.DRAFT).count());
        m.put("totalApplications", apps.size());
        m.put("totalShortlisted", apps.stream().filter(a -> a.getStatus() != Enums.ApplicationStatus.REGISTERED
                && a.getStatus() != Enums.ApplicationStatus.REJECTED).count());
        m.put("totalSelected", apps.stream().filter(a -> a.getStatus() == Enums.ApplicationStatus.SELECTED
                || a.getStatus() == Enums.ApplicationStatus.JOINED).count());
        m.put("totalPlaced", students.findAll().stream().filter(scope::allows).filter(s -> s.getPlacementStatus() == Enums.PlacementStatus.PLACED).count());
        m.put("pendingImports", imports.list(null).stream().filter(i -> i.getStatus() == Enums.ImportStatus.PENDING_VERIFICATION).count());
        m.put("pendingDocuments", documents.pending().size());
        m.put("upcomingDeadlines", all.stream()
                .filter(o -> o.getStatus() == Enums.OpportunityStatus.PUBLISHED && o.getRegistrationDeadline() != null
                        && o.getRegistrationDeadline().isAfter(now))
                .sorted(Comparator.comparing(Opportunity::getRegistrationDeadline)).limit(6)
                .map(o -> Map.of("opportunity", o, "applications", applicationRepo.countByOpportunityId(o.getId()))).toList());
        m.put("upcomingEvents", opportunities.calendarAll().stream()
                .filter(e -> LocalDateTime.parse(e.date()).isAfter(now)).limit(8).toList());
        return m;
    }

    @GetMapping("/calendar")
    public List<OpportunityService.CalendarEvent> calendar() {
        return opportunities.calendarAll();
    }

    // ------------------------------------------------------------------ companies
    @PostMapping("/companies")
    public Company createCompany(@RequestBody Company c) {
        if (c.getName() == null || c.getName().isBlank()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Name is required");
        if (companies.findByNameIgnoreCase(c.getName().trim()).isPresent())
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Company already exists");
        c.setId(null);
        c.setName(c.getName().trim());
        c.setCreatedAt(LocalDateTime.now());
        Company saved = companies.save(c);
        audit.log("COMPANY_CREATE", saved.getName());
        return saved;
    }

    @PutMapping("/companies/{id}")
    public Company updateCompany(@PathVariable Long id, @RequestBody Company c) {
        Company existing = companies.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        c.setId(id);
        c.setCreatedAt(existing.getCreatedAt());
        if (c.getLogoUrl() == null) c.setLogoUrl(existing.getLogoUrl());
        audit.log("COMPANY_UPDATE", c.getName());
        return companies.save(c);
    }

    @DeleteMapping("/companies/{id}")
    public Map<String, Object> deleteCompany(@PathVariable Long id) {
        if (!opportunityRepo.findByCompanyIdOrderByCreatedAtDesc(id).isEmpty() || !placementRepo.findByCompanyIdOrderByPlacementYearDesc(id).isEmpty())
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Company has opportunities or placements and cannot be deleted");
        companies.deleteById(id);
        audit.log("COMPANY_DELETE", "#" + id);
        return Map.of("deleted", id);
    }

    @PostMapping(value = "/companies/{id}/logo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Company companyLogo(@PathVariable Long id, @RequestParam("file") MultipartFile file) {
        Company c = companies.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        c.setLogoUrl(storage.storeLogo(file));
        return companies.save(c);
    }

    /** Generic logo upload (poster generator, notice form). Returns {url}. */
    @PostMapping(value = "/logos", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Map<String, String> uploadLogo(@RequestParam("file") MultipartFile file) {
        return Map.of("url", storage.storeLogo(file));
    }

    // ------------------------------------------------------------------ opportunities
    @GetMapping("/opportunities")
    public List<Map<String, Object>> opportunities() {
        return opportunities.adminList();
    }

    @GetMapping("/opportunities/{id}")
    public Map<String, Object> opportunity(@PathVariable Long id) {
        Opportunity o = opportunities.get(id);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("opportunity", o);
        m.put("displayStatus", OpportunityService.displayStatus(o));
        m.put("eligibleStudents", opportunities.eligibleStudents(o).stream().filter(scope::allows).count());
        m.put("applications", applications.forOpportunityScoped(id, scope::allows));
        return m;
    }

    @PostMapping("/opportunities")
    public Opportunity create(@RequestBody Opportunity o) {
        return opportunities.save(null, o);
    }

    @PutMapping("/opportunities/{id}")
    public Opportunity update(@PathVariable Long id, @RequestBody Opportunity o) {
        return opportunities.save(id, o);
    }

    /** Preview: how many students would be eligible with these (unsaved) rules. */
    @PostMapping("/opportunities/eligibility-preview")
    public Map<String, Object> preview(@RequestBody Opportunity o) {
        List<Student> list = opportunities.eligibleStudents(o);
        Map<String, Long> byDept = new TreeMap<>();
        list.forEach(s -> byDept.merge(s.getDepartment() == null ? "-" : s.getDepartment(), 1L, Long::sum));
        return Map.of("eligible", list.size(), "byDepartment", byDept);
    }

    @PostMapping("/opportunities/{id}/publish")
    public Opportunity publish(@PathVariable Long id) {
        return opportunities.publish(id);
    }

    public record ScheduleRequest(LocalDateTime publishAt) {}

    @PostMapping("/opportunities/{id}/schedule")
    public Opportunity schedule(@PathVariable Long id, @RequestBody ScheduleRequest r) {
        return opportunities.schedule(id, r.publishAt());
    }

    public record StatusRequest(Enums.OpportunityStatus status) {}

    @PostMapping("/opportunities/{id}/status")
    public Opportunity status(@PathVariable Long id, @RequestBody StatusRequest r) {
        return opportunities.setStatus(id, r.status());
    }

    @DeleteMapping("/opportunities/{id}")
    public Map<String, Object> deleteOpportunity(@PathVariable Long id) {
        opportunities.delete(id);
        return Map.of("deleted", id);
    }

    @org.springframework.beans.factory.annotation.Autowired
    private ResumeBookService resumeBooks;
    @org.springframework.beans.factory.annotation.Autowired
    private com.pccoe.placement.security.CollegeScope scope;
    @org.springframework.beans.factory.annotation.Autowired
    private ApplicationRepository appRepoForScope;

    private Student scopedStudent(Long id) {
        Student s = students.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        scope.check(s);
        return s;
    }

    private void checkApplication(Long applicationId) {
        appRepoForScope.findById(applicationId).ifPresent(a -> scope.check(a.getStudent()));
    }
    @org.springframework.beans.factory.annotation.Autowired
    private OfferService offerService;
    @org.springframework.beans.factory.annotation.Autowired
    private PolicyService policyService;
    @org.springframework.beans.factory.annotation.Autowired
    private DebarmentService debarmentService;
    @org.springframework.beans.factory.annotation.Autowired
    private com.pccoe.placement.security.CurrentUser currentUser;

    // ------------------------------------------------------------------ offers
    @GetMapping("/offers")
    public List<Offer> offers(@RequestParam(required = false) Enums.OfferStatus status) {
        return offerService.all(status).stream().filter(o -> scope.allows(o.getStudent())).toList();
    }

    @PutMapping("/offers/{id}")
    public Offer updateOffer(@PathVariable Long id, @RequestBody OfferService.OfferUpdate u) {
        scope.check(offerService.get(id).getStudent());
        return offerService.update(id, u);
    }

    @PostMapping(value = "/offers/{id}/letter", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Offer offerLetterUpload(@PathVariable Long id, @RequestParam("file") MultipartFile file) {
        scope.check(offerService.get(id).getStudent());
        return offerService.attachLetter(id, file);
    }

    @GetMapping("/offers/{id}/letter")
    public ResponseEntity<byte[]> offerLetter(@PathVariable Long id) {
        Offer o = offerService.get(id);
        scope.check(o.getStudent());
        audit.log("OFFER_LETTER_VIEW", "#" + id);
        return StudentController.fileResponse(o.getLetterFileName(), o.getLetterContentType(), offerService.letter(o), false);
    }

    public record OfferResponse(boolean accept, String note) {}

    @PostMapping("/offers/{id}/respond")
    public Offer recordOfferResponse(@PathVariable Long id, @RequestBody OfferResponse r) {
        scope.check(offerService.get(id).getStudent());
        return offerService.recordResponse(id, r.accept(), r.note(), currentUser.username());
    }

    public record Reason(String reason) {}

    @PostMapping("/offers/{id}/revoke")
    public Offer revokeOffer(@PathVariable Long id, @RequestBody Reason r) {
        scope.check(offerService.get(id).getStudent());
        return offerService.revoke(id, r.reason());
    }

    // ------------------------------------------------------------------ student resume profiles
    @org.springframework.beans.factory.annotation.Autowired
    private ProfileBuilderService profileBuilder;

    @GetMapping("/students/{id}/resume-profile")
    public Map<String, Object> studentResumeProfile(@PathVariable Long id) {
        return profileBuilder.view(scopedStudent(id));
    }

    public record VerifySection(String section, boolean verified) {}

    @PostMapping("/students/{id}/resume-profile/verify")
    public Map<String, Object> verifySection(@PathVariable Long id, @RequestBody VerifySection r) {
        scopedStudent(id);
        return profileBuilder.verify(id, r.section(), r.verified(), currentUser.username());
    }

    // ------------------------------------------------------------------ recruiter accounts
    @org.springframework.beans.factory.annotation.Autowired
    private RecruiterService recruiterService;

    @GetMapping("/recruiters")
    public List<Map<String, Object>> recruiters() {
        return recruiterService.listForAdmin();
    }

    public record Approve(Long companyId) {}

    @PostMapping("/recruiters/{id}/approve")
    public RecruiterProfile approveRecruiter(@PathVariable Long id, @RequestBody(required = false) Approve r) {
        return recruiterService.approve(id, r == null ? null : r.companyId(), currentUser.username());
    }

    public record RecruiterStatusChange(Enums.RecruiterStatus status, String note) {}

    @PostMapping("/recruiters/{id}/status")
    public RecruiterProfile recruiterStatus(@PathVariable Long id, @RequestBody RecruiterStatusChange r) {
        return recruiterService.setStatus(id, r.status(), r.note(), currentUser.username());
    }

    // ------------------------------------------------------------------ placement policy & debarments
    @GetMapping("/policy")
    public PolicyService.Policy policy() {
        return policyService.get();
    }

    @PutMapping("/policy")
    public PolicyService.Policy savePolicy(@RequestBody PolicyService.Policy p) {
        scope.requireGroup();
        PolicyService.Policy saved = policyService.save(p);
        audit.log("POLICY_UPDATED", saved.toString());
        return saved;
    }

    @GetMapping("/debarments")
    public List<Debarment> debarments() {
        return debarmentService.all().stream().filter(d -> scope.allows(d.getStudent())).toList();
    }

    public record NewDebarment(String prn, String reason, LocalDateTime until) {}

    @PostMapping("/debarments")
    public Debarment debar(@RequestBody NewDebarment r) {
        students.findByPrnIgnoreCase(r.prn() == null ? "" : r.prn().trim()).ifPresent(scope::check);
        return debarmentService.add(r.prn(), r.reason(), r.until(), currentUser.username());
    }

    @PostMapping("/debarments/{id}/lift")
    public Debarment lift(@PathVariable Long id, @RequestBody Reason r) {
        return debarmentService.lift(id, r.reason(), currentUser.username());
    }

    /** ZIP of applicants' resumes (named PRN_Name) plus registrations.csv with their answers, to send to the company. */
    @GetMapping("/opportunities/{id}/resume-book")
    public ResponseEntity<byte[]> resumeBook(@PathVariable Long id,
                                             @RequestParam(required = false) List<Enums.ApplicationStatus> status,
                                             @RequestParam(required = false) List<Long> ids) {
        List<Long> allowed = ids;
        if (scope.college() != null) {
            allowed = appRepoForScope.findByOpportunityIdOrderByAppliedAtAsc(id).stream().filter(a -> scope.allows(a.getStudent()))
                    .map(Application::getId).filter(x -> ids == null || ids.isEmpty() || ids.contains(x)).toList();
            if (allowed.isEmpty()) allowed = List.of(-1L);
        }
        ResumeBookService.Book b = resumeBooks.build(id, status, allowed);
        return ResponseEntity.ok()
                .header("Content-Disposition", "attachment; filename=\"" + b.fileName() + "\"")
                .header("X-Resume-Count", String.valueOf(b.resumes()))
                .contentType(MediaType.parseMediaType("application/zip"))
                .body(b.zip());
    }

    // ------------------------------------------------------------------ applications
    public record AppUpdate(Enums.ApplicationStatus status, String remarks, Boolean appeared) {}

    @PutMapping("/applications/{id}")
    public Map<String, Object> updateApplication(@PathVariable Long id, @RequestBody AppUpdate r) {
        checkApplication(id);
        return applications.adminView(applications.updateStatus(id, r.status(), r.remarks(), r.appeared()));
    }

    public record BulkUpdate(List<Long> ids, Enums.ApplicationStatus status, String remarks) {}

    @PostMapping("/applications/bulk-status")
    public Map<String, Object> bulk(@RequestBody BulkUpdate r) {
        if (r.ids() == null || r.status() == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "ids and status required");
        r.ids().forEach(this::checkApplication);
        r.ids().forEach(id -> applications.updateStatus(id, r.status(), r.remarks(), null));
        return Map.of("updated", r.ids().size());
    }

    // ------------------------------------------------------------------ students
    @GetMapping("/students")
    public List<Map<String, Object>> students(@RequestParam(required = false) String q,
                                              @RequestParam(required = false) String department,
                                              @RequestParam(required = false) Integer passoutYear,
                                              @RequestParam(required = false) Enums.PlacementStatus status) {
        List<Student> list = (q == null || q.isBlank()) ? students.findAll() : students.search(q.trim());
        Map<Long, Long> appCounts = new HashMap<>();
        applicationRepo.findAll().forEach(a -> appCounts.merge(a.getStudent().getId(), 1L, Long::sum));
        return list.stream()
                .filter(scope::allows)
                .filter(s -> department == null || department.isBlank() || department.equalsIgnoreCase(s.getDepartment()))
                .filter(s -> passoutYear == null || passoutYear.equals(s.getPassoutYear()))
                .filter(s -> status == null || status == s.getPlacementStatus())
                .sorted(Comparator.comparing(Student::getName, Comparator.nullsLast(String::compareToIgnoreCase)))
                .map(s -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("student", s);
                    m.put("applications", appCounts.getOrDefault(s.getId(), 0L));
                    return m;
                }).toList();
    }

    @GetMapping("/students/{id}")
    public Map<String, Object> student(@PathVariable Long id) {
        Student s = scopedStudent(id);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("student", s);
        m.put("applications", applications.forStudent(s));
        m.put("placements", placementRepo.findByStudent_IdOrderByCreatedAtDesc(id));
        m.put("documents", documentRepo.findByStudentIdOrderByUploadedAtDesc(id));
        return m;
    }

    public record StudentStatusUpdate(Enums.PlacementStatus placementStatus) {}

    @PutMapping("/students/{id}/placement-status")
    @Transactional
    public Student setPlacementStatus(@PathVariable Long id, @RequestBody StudentStatusUpdate r) {
        Student s = scopedStudent(id);
        s.setPlacementStatus(r.placementStatus());
        audit.log("STUDENT_STATUS", s.getPrn() + " -> " + r.placementStatus());
        return students.save(s);
    }

    // ------------------------------------------------------------------ documents (verification)
    @GetMapping("/documents/pending")
    @Transactional(readOnly = true)
    public List<Map<String, Object>> pendingDocuments() {
        return documents.pending().stream().filter(d -> scope.allows(d.getStudent())).map(d -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("document", d);
            m.put("studentName", d.getStudent().getName());
            m.put("prn", d.getStudent().getPrn());
            m.put("department", d.getStudent().getDepartment());
            return m;
        }).toList();
    }

    public record VerifyRequest(Enums.VerificationStatus status) {}

    @PutMapping("/documents/{id}/verify")
    public StudentDocument verifyDocument(@PathVariable Long id, @RequestBody VerifyRequest r) {
        scope.check(documents.getAny(id).getStudent());
        return documents.verify(id, r.status());
    }

    @GetMapping("/documents/{id}/download")
    public ResponseEntity<byte[]> downloadDocument(@PathVariable Long id, @RequestParam(defaultValue = "false") boolean inline) {
        StudentDocument d = documents.getAny(id);
        scope.check(d.getStudent());
        audit.log("DOCUMENT_VIEW", "#" + id + " (" + d.getDocType() + ")");
        return StudentController.fileResponse(d, documents.read(d), inline);
    }

    // ------------------------------------------------------------------ placements / results
    @GetMapping("/placements")
    public List<Placement> placements() {
        return placementRepo.findAllByOrderByCreatedAtDesc().stream().filter(p -> scope.allows(p.getCollege())).toList();
    }

    @PostMapping("/placements")
    public Placement createPlacement(@RequestBody Placement p) {
        return placements.save(null, p);
    }

    @PutMapping("/placements/{id}")
    public Placement updatePlacement(@PathVariable Long id, @RequestBody Placement p) {
        placementRepo.findById(id).ifPresent(x -> { if (!scope.allows(x.getCollege())) throw new ResponseStatusException(HttpStatus.NOT_FOUND); });
        return placements.save(id, p);
    }

    @DeleteMapping("/placements/{id}")
    public Map<String, Object> deletePlacement(@PathVariable Long id) {
        placementRepo.findById(id).ifPresent(x -> { if (!scope.allows(x.getCollege())) throw new ResponseStatusException(HttpStatus.NOT_FOUND); });
        placementRepo.deleteById(id);
        audit.log("PLACEMENT_DELETE", "#" + id);
        return Map.of("deleted", id);
    }

    @PostMapping(value = "/placements/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public PlacementService.ImportResult importResults(@RequestParam("file") MultipartFile file) {
        return placements.importResults(file);
    }

    // ------------------------------------------------------------------ email / WhatsApp import
    @GetMapping("/imports")
    public List<Map<String, Object>> imports(@RequestParam(required = false) Enums.ImportSource source) {
        return imports.list(source).stream().map(this::importView).toList();
    }

    @GetMapping("/imports/{id}")
    public Map<String, Object> importDetail(@PathVariable Long id) {
        return importView(imports.get(id));
    }

    public record ImportRequest(Enums.ImportSource source, String subject, String sender, String text) {}

    @PostMapping("/imports")
    public Map<String, Object> createImport(@RequestBody ImportRequest r) {
        ImportService.IngestResult res = imports.ingest(r.source() == null ? Enums.ImportSource.MANUAL_PASTE : r.source(),
                r.subject(), r.sender(), r.text(), LocalDateTime.now());
        ImportedNotice n = res.notice();
        if (!res.duplicate()) audit.log("IMPORT_CREATE", n.getSource() + " #" + n.getId());
        Map<String, Object> v = new LinkedHashMap<>(importView(n));
        v.put("duplicate", res.duplicate());
        return v;
    }

    public record BulkImportRequest(Enums.ImportSource source, String text, String sender) {}

    /** Paste many messages at once (copied chat, WhatsApp "Export chat" .txt, several emails). */
    @PostMapping("/imports/bulk")
    public ImportService.BulkResult bulkImport(@RequestBody BulkImportRequest r) {
        if (r.text() == null || r.text().length() > 5_000_000) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Text is empty or too large");
        return imports.ingestBulk(r.source() == null ? Enums.ImportSource.MANUAL_PASTE : r.source(), r.text(), r.sender());
    }

    @GetMapping("/imports/{id}/context")
    public Map<String, Object> importContext(@PathVariable Long id) {
        return imports.context(id);
    }

    public record CategoryRequest(String category) {}

    @PostMapping("/imports/{id}/category")
    public Map<String, Object> importCategory(@PathVariable Long id, @RequestBody CategoryRequest r) {
        return importView(imports.setCategory(id, r.category()));
    }

    @PostMapping("/imports/{id}/apply-update")
    public Map<String, Object> applyUpdate(@PathVariable Long id, @RequestBody ImportService.UpdateRequest r) {
        return imports.applyUpdate(id, r);
    }

    @PostMapping("/imports/{id}/apply-list")
    public Map<String, Object> applyList(@PathVariable Long id, @RequestBody ImportService.ListRequest r) {
        return imports.applyList(id, r);
    }

    @PostMapping("/imports/{id}/announce")
    public Map<String, Object> announceImport(@PathVariable Long id, @RequestBody ImportService.AnnounceRequest r) {
        return imports.announce(id, r);
    }

    @PutMapping("/imports/{id}")
    public Map<String, Object> editImport(@PathVariable Long id, @RequestBody ExtractedNotice x) {
        return importView(imports.updateExtracted(id, x));
    }

    @PostMapping("/imports/{id}/re-extract")
    public Map<String, Object> reExtract(@PathVariable Long id) {
        return importView(imports.reExtract(id));
    }

    @PostMapping("/imports/{id}/verify")
    public Map<String, Object> verifyImport(@PathVariable Long id, @RequestBody(required = false) ExtractedNotice x) {
        Opportunity o = imports.verify(id, x);
        return Map.of("opportunity", o, "import", importView(imports.get(id)));
    }

    public record RejectRequest(String notes) {}

    @PostMapping("/imports/{id}/reject")
    public Map<String, Object> rejectImport(@PathVariable Long id, @RequestBody(required = false) RejectRequest r) {
        return importView(imports.reject(id, r == null ? null : r.notes()));
    }

    private Map<String, Object> importView(ImportedNotice n) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("notice", n);
        m.put("extracted", imports.read(n.getExtractedJson()));
        return m;
    }

    // ------------------------------------------------------------------ college inbox (IMAP)
    @GetMapping("/mailbox")
    public Map<String, Object> mailbox() {
        return mailbox.view();
    }

    @PutMapping("/mailbox")
    public Map<String, Object> saveMailbox(@RequestBody com.pccoe.placement.importing.MailboxService.Config c) {
        scope.requireGroup();
        return mailbox.save(c);
    }

    @PostMapping("/mailbox/test")
    public Map<String, Object> testMailbox() {
        return mailbox.test();
    }

    @PostMapping("/mailbox/sync")
    public com.pccoe.placement.importing.MailboxService.SyncResult syncMailbox() {
        return mailbox.sync();
    }

    @PostMapping("/mailbox/disconnect")
    public Map<String, Object> disconnectMailbox() {
        scope.requireGroup();
        return mailbox.disconnect();
    }

    // ------------------------------------------------------------------ announcements
    public record Announcement(String title, String message, String department, Integer passoutYear, String college) {}

    @PostMapping("/announcements")
    public Map<String, Object> announce(@RequestBody Announcement a) {
        if (a.title() == null || a.title().isBlank()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Title is required");
        List<Student> targets = students.findAll().stream()
                .filter(scope::allows)
                .filter(s -> a.department() == null || a.department().isBlank() || a.department().equalsIgnoreCase(s.getDepartment()))
                .filter(s -> a.college() == null || a.college().isBlank() || a.college().equalsIgnoreCase(s.getCollege()))
                .filter(s -> a.passoutYear() == null || a.passoutYear().equals(s.getPassoutYear()))
                .toList();
        notifications.notifyAll(targets, Enums.NotificationType.ANNOUNCEMENT, a.title(), a.message(), "/notifications");
        audit.log("ANNOUNCEMENT", a.title() + " -> " + targets.size() + " students");
        return Map.of("sent", targets.size());
    }

    // ------------------------------------------------------------------ settings & audit
    @org.springframework.beans.factory.annotation.Autowired
    private com.pccoe.placement.service.MailBudget mailBudget;
    @org.springframework.beans.factory.annotation.Autowired
    private com.pccoe.placement.repo.NotificationRepository notificationRepo;

    /** How much of the daily email allowance is used, and how many alerts are waiting for the daily summary. */
    @GetMapping("/email-usage")
    public Map<String, Object> emailUsage(@org.springframework.beans.factory.annotation.Value("${app.mail.digest-time:07:30}") String digestTime) {
        Map<String, Object> m = new LinkedHashMap<>(mailBudget.usage());
        m.put("waitingForSummary", notificationRepo.countByEmailState("DIGEST"));
        m.put("digestTime", digestTime);
        m.put("mailConfigured", notifications.mailConfigured());
        return m;
    }

    @GetMapping("/settings")
    public Map<String, String> getSettings() {
        return settings.publicSettings();
    }

    @PutMapping("/settings")
    public Map<String, String> putSettings(@RequestBody Map<String, String> body) {
        scope.requireGroup();
        Set<String> allowed = Set.of(SettingsService.COLLEGE_NAME, SettingsService.COLLEGE_SHORT,
                SettingsService.COLLEGE_LOGO, SettingsService.POSTER_EXTRA_FIELDS);
        body.forEach((k, v) -> { if (allowed.contains(k)) settings.set(k, v); });
        audit.log("SETTINGS_UPDATE", String.join(",", body.keySet()));
        return settings.publicSettings();
    }

    @PostMapping(value = "/settings/college-logo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Map<String, String> collegeLogo(@RequestParam("file") MultipartFile file) {
        settings.set(SettingsService.COLLEGE_LOGO, storage.storeLogo(file));
        return settings.publicSettings();
    }

    @GetMapping("/audit")
    public List<AuditLog> auditLog() {
        return audit.recent();
    }
}
