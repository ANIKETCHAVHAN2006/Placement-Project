package com.pccoe.placement.importing;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pccoe.placement.importing.ExtractedNotice.Person;
import com.pccoe.placement.model.*;
import com.pccoe.placement.repo.*;
import com.pccoe.placement.security.CurrentUser;
import com.pccoe.placement.service.*;
import com.pccoe.placement.util.Lists;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Pipeline: raw message -> extraction (AI_EXTRACTED) -> PENDING_VERIFICATION -> admin action -> VERIFIED / PUBLISHED.
 * The admin action depends on the message type:
 * <ul>
 *   <li>NEW_DRIVE: verify -> draft opportunity -> publish</li>
 *   <li>DRIVE_UPDATE: attach to an existing opportunity, update its dates/links, notify registered students</li>
 *   <li>SHORTLIST / SELECTION: match listed names to students, update their application status (selection records a placement)</li>
 *   <li>EVENT / SCHOLARSHIP / VOLUNTEER / NOTICE: send as a targeted announcement</li>
 * </ul>
 * Nothing reaches students without an explicit admin action. Identical messages are stored once.
 */
@Service
public class ImportService {
    public static final List<String> CATEGORIES = List.of("NEW_DRIVE", "DRIVE_UPDATE", "SHORTLIST", "SELECTION", "EVENT", "SCHOLARSHIP", "VOLUNTEER", "NOTICE");

    private final ImportedNoticeRepository repo;
    private final NoticeExtractor extractor;
    private final CompanyRepository companies;
    private final OpportunityRepository opportunities;
    private final StudentRepository students;
    private final ApplicationRepository applications;
    private final DocumentRepository documents;
    private final ApplicationService applicationService;
    private final PlacementService placementService;
    private final NotificationService notifications;
    private final ObjectMapper mapper;
    private final CurrentUser currentUser;
    private final AuditService audit;

    public ImportService(ImportedNoticeRepository repo, NoticeExtractor extractor, CompanyRepository companies,
                         OpportunityRepository opportunities, StudentRepository students, ApplicationRepository applications,
                         DocumentRepository documents, ApplicationService applicationService, PlacementService placementService,
                         NotificationService notifications, ObjectMapper mapper, CurrentUser currentUser, AuditService audit) {
        this.repo = repo;
        this.extractor = extractor;
        this.companies = companies;
        this.opportunities = opportunities;
        this.students = students;
        this.applications = applications;
        this.documents = documents;
        this.applicationService = applicationService;
        this.placementService = placementService;
        this.notifications = notifications;
        this.mapper = mapper;
        this.currentUser = currentUser;
        this.audit = audit;
    }

    // ------------------------------------------------------------------ ingestion

    public record IngestResult(ImportedNotice notice, boolean duplicate) {}

    public record BulkResult(int total, int created, int duplicates, Map<String, Long> byCategory, List<Long> ids) {}

    /** Company names the system already knows (companies table + recent imports), keyed for fuzzy matching. */
    private final class KnownCompanies {
        final Map<String, String> byKey = new LinkedHashMap<>();
        /** companies that already have a drive (opportunity or NEW_DRIVE import) */
        final Set<String> withDrive = new HashSet<>();

        KnownCompanies() {
            for (Company c : companies.findAll()) add(c.getName(), false);
            for (Opportunity o : opportunities.findAll()) withDrive.add(key(o.getCompany().getName()));
            for (ImportedNotice n : repo.findAllByOrderByReceivedAtDesc().stream().limit(400).toList()) {
                ExtractedNotice x = read(n.getExtractedJson());
                if (x.companyName != null) add(x.companyName, "NEW_DRIVE".equals(n.getCategory()));
            }
        }

        void add(String name, boolean drive) {
            if (name == null) return;
            for (String k : aliases(name)) byKey.putIfAbsent(k, name);
            if (drive) withDrive.add(key(name));
        }

        /** Canonical known name whose alias appears in the text, longest alias first. */
        String find(String text) {
            String t = " " + norm(text) + " ";
            return byKey.entrySet().stream()
                    .filter(e -> t.contains(" " + e.getKey() + " "))
                    .max(Comparator.comparingInt(e -> e.getKey().length()))
                    .map(Map.Entry::getValue).orElse(null);
        }

        boolean hasDrive(String name) {
            return name != null && withDrive.contains(key(name));
        }
    }

    static String norm(String s) {
        return s == null ? "" : s.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9& ]", " ").replaceAll("\\s+", " ").trim();
    }

    static String key(String company) {
        return norm(company).replaceAll("\\b(pvt|private|ltd|limited|llp|inc|corp|india|the)\\b", "").replaceAll("\\s+", " ").trim();
    }

    /** "Faurecia India Private Limited (FORVIA)" -> [faurecia, forvia]; "Newgen Software Technologies Ltd" -> [newgen software technologies, newgen]. */
    static Set<String> aliases(String company) {
        Set<String> out = new LinkedHashSet<>();
        java.util.regex.Matcher paren = java.util.regex.Pattern.compile("\\(([^)]{2,40})\\)").matcher(company);
        while (paren.find()) {
            String a = key(paren.group(1).replaceAll("(?i)formerly", ""));
            if (a.length() >= 3) out.add(a);
        }
        String core = key(company.replaceAll("\\([^)]*\\)", " "));
        if (core.length() >= 3) out.add(core);
        String[] w = core.split(" ");
        if (w.length >= 2 && w[0].length() >= 5 && !Set.of("great", "important", "urgent", "global", "indian").contains(w[0])) out.add(w[0]);
        if (w.length >= 3) out.add(w[0] + " " + w[1]);
        return out;
    }

    @Transactional
    public IngestResult ingest(Enums.ImportSource source, String subject, String sender, String rawText, LocalDateTime receivedAt) {
        return ingest(source, subject, sender, rawText, receivedAt, new KnownCompanies());
    }

    private IngestResult ingest(Enums.ImportSource source, String subject, String sender, String rawText,
                                LocalDateTime receivedAt, KnownCompanies known) {
        if (rawText == null || rawText.isBlank()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Message text is empty");
        LocalDateTime at = receivedAt == null ? LocalDateTime.now() : receivedAt;
        NoticeExtractor.Extraction e = extractor.extract(subject, rawText, at);
        ExtractedNotice x = e.notice();

        String hash = sha256(norm(x.headline) + "\n" + norm(x.cleanedText));
        Optional<ImportedNotice> dup = repo.findFirstByContentHash(hash);
        if (dup.isPresent()) {
            ImportedNotice d = dup.get();
            d.setDuplicateCount((d.getDuplicateCount() == null ? 0 : d.getDuplicateCount()) + 1);
            return new IngestResult(repo.save(d), true);
        }

        // Prefer the canonical name of a company we already know.
        String canonical = known.find(x.headline);
        if (canonical == null && x.companyName != null) canonical = known.find(x.companyName);
        if (canonical != null) x.companyName = canonical;
        if (x.companyName != null && x.companyName.length() > 150) x.companyName = x.companyName.substring(0, 150);
        // A reminder / update about a drive that already exists becomes an update.
        if ("NEW_DRIVE".equals(x.category) && x.updateHint && known.hasDrive(x.companyName)) {
            x.category = "DRIVE_UPDATE";
            x.warnings.removeIf(w -> w.startsWith("This looks like a reminder"));
        }
        known.add(x.companyName, "NEW_DRIVE".equals(x.category));

        ImportedNotice n = new ImportedNotice();
        n.setSource(source);
        n.setSubject(subject);
        n.setSender(sender);
        n.setRawText(rawText); // original preserved for reference
        n.setReceivedAt(at);
        n.setHeadline(trim(x.headline, 600));
        n.setCategory(x.category);
        n.setContentHash(hash);
        n.setExtractedJson(write(x));
        n.setConfidence(e.confidence());
        n.setExtractorName(extractor.name());
        n.setStatus(Enums.ImportStatus.AI_EXTRACTED);
        repo.save(n);
        n.setStatus(Enums.ImportStatus.PENDING_VERIFICATION); // the only automatic transition
        return new IngestResult(repo.save(n), false);
    }

    /** Splits pasted / exported chat text into messages and ingests each one. */
    @Transactional
    public BulkResult ingestBulk(Enums.ImportSource source, String text, String sender) {
        List<MessageSplitter.Message> msgs = MessageSplitter.split(text);
        if (msgs.isEmpty()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No messages found in the text");
        if (msgs.size() > 1000) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Import at most 1000 messages at a time");
        KnownCompanies known = new KnownCompanies();
        int created = 0, duplicates = 0;
        Map<String, Long> byCategory = new TreeMap<>();
        List<Long> ids = new ArrayList<>();
        for (MessageSplitter.Message m : msgs) {
            IngestResult r = ingest(source, null, m.sender() != null ? m.sender() : sender, m.text(), m.timestamp(), known);
            if (r.duplicate()) duplicates++;
            else {
                created++;
                ids.add(r.notice().getId());
                byCategory.merge(r.notice().getCategory(), 1L, Long::sum);
            }
        }
        audit.log("IMPORT_BULK", source + ": " + msgs.size() + " messages, " + created + " new, " + duplicates + " duplicates");
        return new BulkResult(msgs.size(), created, duplicates, byCategory, ids);
    }

    // ------------------------------------------------------------------ queries / edits

    public List<ImportedNotice> list(Enums.ImportSource source) {
        return source == null ? repo.findAllByOrderByReceivedAtDesc() : repo.findBySourceOrderByReceivedAtDesc(source);
    }

    public ImportedNotice get(Long id) {
        return repo.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Import not found"));
    }

    @Transactional
    public ImportedNotice updateExtracted(Long id, ExtractedNotice edited) {
        ImportedNotice n = get(id);
        requirePending(n);
        n.setExtractedJson(write(edited));
        if (edited.category != null && CATEGORIES.contains(edited.category)) n.setCategory(edited.category);
        return repo.save(n);
    }

    @Transactional
    public ImportedNotice setCategory(Long id, String category) {
        if (category == null || !CATEGORIES.contains(category)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown type");
        ImportedNotice n = get(id);
        requirePending(n);
        ExtractedNotice x = read(n.getExtractedJson());
        x.category = category;
        n.setCategory(category);
        n.setExtractedJson(write(x));
        return repo.save(n);
    }

    @Transactional
    public ImportedNotice reExtract(Long id) {
        ImportedNotice n = get(id);
        requirePending(n);
        NoticeExtractor.Extraction e = extractor.extract(n.getSubject(), n.getRawText(), n.getReceivedAt());
        String canonical = new KnownCompanies().find(e.notice().headline);
        if (canonical != null) e.notice().companyName = canonical;
        n.setExtractedJson(write(e.notice()));
        n.setCategory(e.notice().category);
        n.setHeadline(trim(e.notice().headline, 600));
        n.setConfidence(e.confidence());
        n.setExtractorName(extractor.name());
        return repo.save(n);
    }

    // ------------------------------------------------------------------ review context

    public record PersonMatch(String name, String email, String note, String match, List<Map<String, Object>> students) {}

    /** Candidate opportunities for this notice and, for lists, which students the names belong to. */
    public Map<String, Object> context(Long id) {
        ImportedNotice n = get(id);
        ExtractedNotice x = read(n.getExtractedJson());
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("opportunities", candidateOpportunities(x));
        if (!x.people.isEmpty()) m.put("people", matchPeople(x.people));
        return m;
    }

    private List<Map<String, Object>> candidateOpportunities(ExtractedNotice x) {
        Set<String> keys = x.companyName == null ? Set.of() : aliases(x.companyName);
        String headline = " " + norm(x.headline) + " ";
        List<Opportunity> all = opportunities.findAllByOrderByCreatedAtDesc();
        List<Map<String, Object>> out = new ArrayList<>();
        for (Opportunity o : all) {
            Set<String> ok = aliases(o.getCompany().getName());
            boolean match = ok.stream().anyMatch(k -> keys.contains(k) || headline.contains(" " + k + " "));
            if (!match && o.getStatus() == Enums.OpportunityStatus.ARCHIVED) continue;
            Map<String, Object> r = new LinkedHashMap<>();
            r.put("id", o.getId());
            r.put("company", o.getCompany().getName());
            r.put("role", o.getRole());
            r.put("status", o.getStatus());
            r.put("match", match);
            r.put("registered", applications.countByOpportunityId(o.getId()));
            out.add(r);
        }
        out.sort(Comparator.comparing((Map<String, Object> r) -> !(Boolean) r.get("match")));
        return out.stream().limit(60).toList();
    }

    private static Set<String> nameTokens(String s) {
        return Arrays.stream(norm(s).split(" ")).filter(t -> t.length() > 1 && !Set.of("mr", "ms", "mrs", "miss", "dr").contains(t))
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    List<PersonMatch> matchPeople(List<Person> people) {
        List<Student> all = students.findAll();
        Map<String, Student> byEmail = new HashMap<>();
        all.forEach(s -> { if (s.getEmail() != null) byEmail.put(s.getEmail().toLowerCase(Locale.ROOT), s); });
        Map<Long, Set<String>> tokens = new HashMap<>();
        all.forEach(s -> tokens.put(s.getId(), nameTokens(s.getName())));
        List<PersonMatch> out = new ArrayList<>();
        for (Person p : people) {
            List<Student> found = new ArrayList<>();
            String how = "none";
            if (p.email != null && byEmail.containsKey(p.email)) { found.add(byEmail.get(p.email)); how = "email"; }
            else {
                Set<String> pt = nameTokens(p.name);
                for (Student s : all) {
                    Set<String> st = tokens.get(s.getId());
                    if (Math.min(pt.size(), st.size()) >= 2 && (st.containsAll(pt) || pt.containsAll(st))) found.add(s);
                }
                how = found.size() == 1 ? "name" : found.size() > 1 ? "ambiguous" : "none";
            }
            List<Map<String, Object>> cands = found.stream().limit(5).map(s -> {
                Map<String, Object> r = new LinkedHashMap<>();
                r.put("id", s.getId());
                r.put("name", s.getName());
                r.put("prn", s.getPrn());
                r.put("department", s.getDepartment());
                r.put("passoutYear", s.getPassoutYear());
                return r;
            }).toList();
            out.add(new PersonMatch(p.name, p.email, p.note, how, cands));
        }
        return out;
    }

    // ------------------------------------------------------------------ actions

    /** NEW_DRIVE: admin confirms the (edited) fields; creates a DRAFT opportunity linked to this notice. */
    @Transactional
    public Opportunity verify(Long id, ExtractedNotice edited) {
        ImportedNotice n = get(id);
        requirePending(n);
        ExtractedNotice x = edited != null ? edited : read(n.getExtractedJson());
        if (x.companyName == null || x.companyName.isBlank())
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Company name is required before verifying");
        if (x.role == null || x.role.isBlank())
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Role is required before verifying");

        Company c = companies.findByNameIgnoreCase(x.companyName.trim()).orElseGet(() -> {
            Company nc = new Company();
            nc.setName(x.companyName.trim());
            nc.setWebsite(x.companyWebsite == null ? null : (x.companyWebsite.startsWith("http") ? x.companyWebsite : "https://" + x.companyWebsite));
            nc.setIndustry(x.industry);
            nc.setDescription(trim(x.companyDescription, 2000));
            nc.setLocation(x.location);
            return companies.save(nc);
        });

        Opportunity o = new Opportunity();
        o.setCompany(c);
        o.setRole(trim(x.role.trim(), 250));
        o.setDescription(trim(x.jobDescription != null ? x.jobDescription : x.cleanedText, 5000));
        o.setJobType(parse(Enums.JobType.class, x.jobType, Enums.JobType.FULL_TIME));
        o.setInternshipSeason(parse(Enums.InternshipSeason.class, x.internshipSeason, null));
        o.setWorkMode(parse(Enums.WorkMode.class, x.workMode, Enums.WorkMode.ON_SITE));
        o.setPpoAvailable(o.getJobType() == Enums.JobType.INTERNSHIP_PPO || x.ppoPackageLpa != null);
        o.setPackageLpa(x.packageLpa);
        o.setPackageMaxLpa(x.packageMaxLpa);
        o.setPpoPackageLpa(x.ppoPackageLpa);
        o.setStipendPerMonth(x.stipendPerMonth);
        o.setDuration(trim(x.duration, 250));
        o.setDurationMonths(x.durationMonths);
        o.setLocation(trim(x.location, 250));
        o.setVacancies(x.vacancies);
        o.setEligibleColleges(Lists.join(x.colleges));
        o.setEligibleDepartments(Lists.join(x.departments));
        o.setEligibleCourses(Lists.join(x.courses));
        o.setEligiblePassoutYears(x.passoutYears == null ? null : Lists.join(x.passoutYears.stream().map(String::valueOf).toList()));
        o.setMinCgpa(x.minCgpa);
        o.setMinPercentage(x.minPercentage);
        o.setMaxBacklogs(x.maxBacklogs);
        o.setActiveBacklogsAllowed(x.activeBacklogsAllowed == null ? Boolean.FALSE : x.activeBacklogsAllowed);
        o.setUnplacedOnly(x.unplacedOnly);
        o.setGenderRestriction(x.genderRestriction);
        o.setBondDetails(trim(x.bondDetails, 1000));
        o.setOtherRequirements(trim(x.otherRequirements, 2000));
        o.setNoticeDate(n.getReceivedAt());
        o.setRegistrationStart(n.getReceivedAt());
        o.setRegistrationDeadline(x.registrationDeadline);
        o.setDriveDate(x.driveDate);
        o.setAptitudeTestDate(x.testDate);
        o.setTechnicalInterviewDate(x.interviewDate);
        o.setPresentationDate(x.presentationDate);
        o.setApplicationLink(trim(x.applicationLink, 250));
        o.setCompanyRegistrationLink(trim(x.companyRegistrationLink, 250));
        o.setContactPerson(trim(x.contactPerson, 250));
        o.setContactEmail(trim(x.contactEmail, 250));
        List<String> instr = new ArrayList<>();
        if (x.instructions != null) instr.add(x.instructions);
        if (!x.otherLinks.isEmpty()) instr.add("Links: " + String.join(" ", x.otherLinks));
        o.setInstructions(trim(instr.isEmpty() ? null : String.join("\n", instr), 3000));
        o.setStatus(Enums.OpportunityStatus.DRAFT);
        o.setSource(n.getSource() == Enums.ImportSource.WHATSAPP ? Enums.OpportunitySource.WHATSAPP : Enums.OpportunitySource.EMAIL);
        o.setImportedNoticeId(n.getId());
        o.setAcademicYear(PlacementService.academicYear(LocalDate.now()));
        opportunities.save(o);

        n.setExtractedJson(write(x));
        n.setStatus(Enums.ImportStatus.VERIFIED);
        n.setOpportunityId(o.getId());
        markReviewed(n, null);
        repo.save(n);
        audit.log("IMPORT_VERIFY", "Import #" + id + " -> draft opportunity #" + o.getId() + " (" + c.getName() + ")");
        return o;
    }

    public record UpdateRequest(Long opportunityId, ExtractedNotice fields, String title, String message, boolean notifyEligible) {}

    /** DRIVE_UPDATE: copies new dates/links onto the drive and tells its registered students (optionally eligible ones too). */
    @Transactional
    public Map<String, Object> applyUpdate(Long id, UpdateRequest r) {
        ImportedNotice n = get(id);
        requirePending(n);
        if (r.opportunityId() == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose the drive this update belongs to");
        Opportunity o = opportunities.findById(r.opportunityId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Opportunity not found"));
        ExtractedNotice x = r.fields() != null ? r.fields() : read(n.getExtractedJson());
        List<String> changed = new ArrayList<>();
        if (x.driveDate != null && !x.driveDate.equals(o.getDriveDate())) { o.setDriveDate(x.driveDate); changed.add("drive date"); }
        if (x.registrationDeadline != null && !x.registrationDeadline.equals(o.getRegistrationDeadline())) { o.setRegistrationDeadline(x.registrationDeadline); changed.add("registration deadline"); }
        if (x.testDate != null && !x.testDate.equals(o.getAptitudeTestDate())) { o.setAptitudeTestDate(x.testDate); changed.add("test date"); }
        if (x.interviewDate != null && !x.interviewDate.equals(o.getTechnicalInterviewDate())) { o.setTechnicalInterviewDate(x.interviewDate); changed.add("interview date"); }
        if (x.applicationLink != null && o.getApplicationLink() == null) { o.setApplicationLink(trim(x.applicationLink, 250)); changed.add("application link"); }
        if (x.companyRegistrationLink != null && !x.companyRegistrationLink.equals(o.getCompanyRegistrationLink())) { o.setCompanyRegistrationLink(trim(x.companyRegistrationLink, 250)); changed.add("company registration link"); }
        if (o.getStatus() == Enums.OpportunityStatus.CLOSED && x.registrationDeadline != null && x.registrationDeadline.isAfter(LocalDateTime.now())) {
            o.setStatus(Enums.OpportunityStatus.PUBLISHED);
            changed.add("registration reopened");
        }
        o.setUpdatedAt(LocalDateTime.now());
        opportunities.save(o);

        Set<Long> seen = new HashSet<>();
        List<Student> targets = new ArrayList<>();
        applications.findByOpportunityIdOrderByAppliedAtAsc(o.getId()).forEach(a -> { if (seen.add(a.getStudent().getId())) targets.add(a.getStudent()); });
        if (r.notifyEligible() && o.getStatus() == Enums.OpportunityStatus.PUBLISHED) {
            EligibilityService el = new EligibilityService();
            for (Student s : students.findAll()) if (!seen.contains(s.getId()) && el.isEligible(s, o)) { seen.add(s.getId()); targets.add(s); }
        }
        String title = r.title() != null && !r.title().isBlank() ? r.title() : o.getCompany().getName() + ": update";
        String message = r.message() != null && !r.message().isBlank() ? r.message() : trim(x.cleanedText, 600);
        if (o.getStatus() == Enums.OpportunityStatus.PUBLISHED || o.getStatus() == Enums.OpportunityStatus.CLOSED)
            notifications.notifyAll(targets, Enums.NotificationType.STATUS_UPDATE, trim(title, 250), trim(message, 1900), "/opportunities/" + o.getId());

        n.setOpportunityId(o.getId());
        n.setStatus(Enums.ImportStatus.PUBLISHED);
        markReviewed(n, changed.isEmpty() ? "No field changes" : "Updated " + String.join(", ", changed));
        repo.save(n);
        audit.log("IMPORT_UPDATE", "Import #" + id + " -> opportunity #" + o.getId() + " (" + String.join(", ", changed) + "), notified " + targets.size());
        return Map.of("changed", changed, "notified", targets.size(), "opportunityId", o.getId());
    }

    public record ListRequest(Long opportunityId, List<Long> studentIds, Enums.ApplicationStatus status,
                              String companyName, String role, Enums.JobType jobType, Double packageLpa,
                              Integer stipendPerMonth, String location) {}

    /** SHORTLIST / SELECTION: updates (or creates) applications for the matched students. */
    @Transactional
    public Map<String, Object> applyList(Long id, ListRequest r) {
        ImportedNotice n = get(id);
        requirePending(n);
        if (r.studentIds() == null || r.studentIds().isEmpty())
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Select at least one matched student");
        Enums.ApplicationStatus status = r.status() == null ? Enums.ApplicationStatus.SHORTLISTED : r.status();
        int updated = 0, placements = 0;
        if (r.opportunityId() != null) {
            Opportunity o = opportunities.findById(r.opportunityId())
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Opportunity not found"));
            for (Long sid : new LinkedHashSet<>(r.studentIds())) {
                Student s = students.findById(sid).orElse(null);
                if (s == null) continue;
                Application a = applications.findByStudentIdAndOpportunityId(sid, o.getId()).orElseGet(() -> {
                    // Registered outside the portal (e.g. Google Form) - record it now.
                    Application na = new Application();
                    na.setStudent(s);
                    na.setOpportunity(o);
                    na.setResume(documents.findByStudentIdAndCategory(sid, Enums.DocumentCategory.RESUME).stream()
                            .filter(StudentDocument::isDefaultResume).findFirst().orElse(null));
                    na.setRemarks("Added from imported list");
                    return applications.save(na);
                });
                if (a.getStatus() != status) {
                    applicationService.updateStatus(a.getId(), status, null, null);
                    updated++;
                    if (status == Enums.ApplicationStatus.SELECTED || status == Enums.ApplicationStatus.JOINED) placements++;
                }
            }
            n.setOpportunityId(o.getId());
        } else {
            if (status != Enums.ApplicationStatus.SELECTED && status != Enums.ApplicationStatus.JOINED)
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose the drive for a shortlist");
            if (r.companyName() == null || r.companyName().isBlank())
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Company is required");
            for (Long sid : new LinkedHashSet<>(r.studentIds())) {
                Student s = students.findById(sid).orElse(null);
                if (s == null) continue;
                Placement p = new Placement();
                p.setStudentName(s.getName());
                p.setPrn(s.getPrn());
                p.setDepartment(s.getDepartment());
                p.setCollege(s.getCollege());
                p.setCompanyName(r.companyName());
                p.setRole(r.role() == null || r.role().isBlank() ? (r.jobType() != null && r.jobType().name().startsWith("INTERN") ? "Intern" : "-") : r.role());
                p.setJobType(r.jobType() == null ? Enums.JobType.FULL_TIME : r.jobType());
                p.setPackageLpa(r.packageLpa());
                p.setStipendPerMonth(r.stipendPerMonth());
                p.setLocation(r.location());
                p.setShowInGallery(true);
                placementService.save(null, p);
                notifications.notify(s, Enums.NotificationType.SELECTED, "Congratulations! Selected at " + r.companyName(),
                        "Your selection has been recorded. Your placement poster is ready in My Placements.", "/placements");
                placements++;
                updated++;
            }
        }
        n.setStatus(Enums.ImportStatus.PUBLISHED);
        markReviewed(n, updated + " students updated");
        repo.save(n);
        audit.log("IMPORT_LIST", "Import #" + id + ": " + updated + " students -> " + status);
        return Map.of("updated", updated, "placements", placements);
    }

    public record AnnounceRequest(String title, String message, List<String> departments, List<Integer> passoutYears, List<String> colleges) {}

    /** EVENT / SCHOLARSHIP / VOLUNTEER / NOTICE: sends the notice to the targeted students. */
    @Transactional
    public Map<String, Object> announce(Long id, AnnounceRequest r) {
        ImportedNotice n = get(id);
        requirePending(n);
        ExtractedNotice x = read(n.getExtractedJson());
        String title = r.title() != null && !r.title().isBlank() ? r.title() : x.headline;
        String message = r.message() != null && !r.message().isBlank() ? r.message() : x.cleanedText;
        if (title == null || title.isBlank()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Title is required");
        List<String> depts = r.departments() == null ? List.of() : r.departments();
        List<Integer> years = r.passoutYears() == null ? List.of() : r.passoutYears();
        List<String> cols = r.colleges() == null ? List.of() : r.colleges();
        List<Student> targets = students.findAll().stream()
                .filter(s -> depts.isEmpty() || depts.stream().anyMatch(d -> d.equalsIgnoreCase(s.getDepartment())))
                .filter(s -> years.isEmpty() || years.contains(s.getPassoutYear()))
                .filter(s -> cols.isEmpty() || cols.stream().anyMatch(c -> c.equalsIgnoreCase(s.getCollege())))
                .toList();
        notifications.notifyAll(targets, Enums.NotificationType.ANNOUNCEMENT, trim(title, 250), trim(message, 1900), "/notifications");
        n.setStatus(Enums.ImportStatus.PUBLISHED);
        markReviewed(n, "Announced to " + targets.size() + " students");
        repo.save(n);
        audit.log("IMPORT_ANNOUNCE", "Import #" + id + " -> " + targets.size() + " students");
        return Map.of("sent", targets.size());
    }

    @Transactional
    public ImportedNotice reject(Long id, String notes) {
        ImportedNotice n = get(id);
        requirePending(n);
        n.setStatus(Enums.ImportStatus.REJECTED);
        markReviewed(n, notes);
        audit.log("IMPORT_REJECT", "Import #" + id + (notes == null ? "" : ": " + notes));
        return repo.save(n);
    }

    // ------------------------------------------------------------------ helpers

    private void markReviewed(ImportedNotice n, String notes) {
        n.setReviewedBy(currentUser.username());
        n.setReviewedAt(LocalDateTime.now());
        if (notes != null) n.setReviewNotes(trim(notes, 250));
    }

    private void requirePending(ImportedNotice n) {
        if (n.getStatus() != Enums.ImportStatus.PENDING_VERIFICATION && n.getStatus() != Enums.ImportStatus.AI_EXTRACTED)
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This import was already " + n.getStatus().name().toLowerCase(Locale.ROOT).replace('_', ' '));
    }

    private static <E extends Enum<E>> E parse(Class<E> type, String v, E fallback) {
        if (v == null || v.isBlank()) return fallback;
        try { return Enum.valueOf(type, v.trim().toUpperCase(Locale.ROOT)); } catch (Exception e) { return fallback; }
    }

    private static String trim(String s, int max) {
        return s == null ? null : (s.length() <= max ? s : s.substring(0, max - 1) + "…");
    }

    private static String sha256(String s) {
        try {
            byte[] d = MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8));
            StringBuilder b = new StringBuilder();
            for (byte x : d) b.append(String.format("%02x", x));
            return b.toString();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private String write(ExtractedNotice x) {
        try { return mapper.writeValueAsString(x); } catch (Exception e) { throw new IllegalStateException(e); }
    }

    public ExtractedNotice read(String json) {
        try { return mapper.readValue(json, ExtractedNotice.class); } catch (Exception e) { return new ExtractedNotice(); }
    }
}
