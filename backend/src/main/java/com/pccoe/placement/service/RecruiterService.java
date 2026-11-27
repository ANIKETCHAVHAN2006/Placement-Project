package com.pccoe.placement.service;

import com.pccoe.placement.model.*;
import com.pccoe.placement.repo.*;
import com.pccoe.placement.util.Csv;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.*;

/**
 * Company (recruiter) accounts: sign-up with a work email, email code, approval by the placement cell, and
 * the recruiter's own drives. Every recruiter query is limited to the company the account is linked to.
 */
@Service
public class RecruiterService {
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private MailBudget mailBudget;
    private static final Logger log = LoggerFactory.getLogger(RecruiterService.class);
    /** Free mail providers: recruiters must use their company's own domain. */
    static final Set<String> FREE_MAIL = Set.of("gmail.com", "googlemail.com", "yahoo.com", "yahoo.co.in", "yahoo.in", "outlook.com", "hotmail.com",
            "live.com", "msn.com", "rediffmail.com", "icloud.com", "me.com", "aol.com", "proton.me", "protonmail.com", "zoho.com", "zohomail.in",
            "yandex.com", "mail.com", "gmx.com", "tutanota.com");
    /** Statuses a recruiter may set. JOINED stays with the placement cell. */
    static final Set<Enums.ApplicationStatus> RECRUITER_STATUSES = EnumSet.of(Enums.ApplicationStatus.SHORTLISTED, Enums.ApplicationStatus.TEST,
            Enums.ApplicationStatus.TECHNICAL_INTERVIEW, Enums.ApplicationStatus.HR_INTERVIEW, Enums.ApplicationStatus.SELECTED,
            Enums.ApplicationStatus.REJECTED, Enums.ApplicationStatus.WAITLISTED);

    private final RecruiterProfileRepository profiles;
    private final UserRepository users;
    private final CompanyRepository companies;
    private final OpportunityRepository opportunities;
    private final ApplicationRepository applicationRepo;
    private final OpportunityService opportunityService;
    private final ApplicationService applications;
    private final PasswordEncoder encoder;
    private final AuditService audit;
    private final ObjectProvider<JavaMailSender> mail;
    private final SecureRandom random = new SecureRandom();
    private final String from;
    private final boolean devShowCode;
    private final Set<String> collegeDomains;

    public RecruiterService(RecruiterProfileRepository profiles, UserRepository users, CompanyRepository companies,
                            OpportunityRepository opportunities, ApplicationRepository applicationRepo, OpportunityService opportunityService,
                            ApplicationService applications, PasswordEncoder encoder, AuditService audit, ObjectProvider<JavaMailSender> mail,
                            @Value("${app.mail-from}") String from, @Value("${app.auth.dev-show-code}") boolean devShowCode,
                            @Value("${app.auth.allowed-email-domains}") String collegeDomains) {
        this.profiles = profiles;
        this.users = users;
        this.companies = companies;
        this.opportunities = opportunities;
        this.applicationRepo = applicationRepo;
        this.opportunityService = opportunityService;
        this.applications = applications;
        this.encoder = encoder;
        this.audit = audit;
        this.mail = mail;
        this.from = from;
        this.devShowCode = devShowCode;
        this.collegeDomains = new HashSet<>(Arrays.stream(collegeDomains.split(",")).map(String::trim).map(String::toLowerCase).toList());
    }

    // ------------------------------------------------------------------ sign-up

    public record Signup(String companyName, String website, String contactName, String designation, String email, String phone, String password) {}

    @Transactional
    public Map<String, Object> signup(Signup r) {
        String email = r.email() == null ? "" : r.email().trim().toLowerCase(Locale.ROOT);
        if (!email.matches("[^@\\s]+@[^@\\s]+\\.[a-z]{2,}")) throw bad("Enter a valid work email");
        String domain = email.substring(email.indexOf('@') + 1);
        if (FREE_MAIL.contains(domain)) throw bad("Use your company email address. Personal addresses like @" + domain + " are not accepted.");
        if (collegeDomains.contains(domain)) throw bad("College staff and students can't register as recruiters");
        if (blank(r.companyName()) || blank(r.contactName())) throw bad("Company name and your name are required");
        String pw = r.password() == null ? "" : r.password();
        if (pw.length() < 10 || !pw.matches(".*[A-Za-z].*") || !pw.matches(".*\\d.*")) throw bad("Use a password of at least 10 characters with letters and numbers");
        if (users.findByUsernameIgnoreCase(email).isPresent() || profiles.findByEmailIgnoreCase(email).isPresent())
            throw new ResponseStatusException(HttpStatus.CONFLICT, "An account with this email already exists. Log in, or contact the placement cell.");

        User u = new User();
        u.setUsername(email);
        u.setEmail(email);
        u.setRole(Enums.Role.RECRUITER);
        u.setDisplayName(clip(r.contactName(), 120));
        u.setPasswordHash(encoder.encode(pw));
        u.setActive(false);
        users.save(u);

        RecruiterProfile p = new RecruiterProfile();
        p.setUserId(u.getId());
        p.setEmail(email);
        p.setContactName(clip(r.contactName(), 120));
        p.setDesignation(clip(r.designation(), 120));
        p.setPhone(clip(r.phone(), 30));
        p.setCompanyName(clip(r.companyName(), 200));
        p.setWebsite(clip(r.website(), 200));
        companies.findByNameIgnoreCase(p.getCompanyName().trim()).ifPresent(c -> p.setCompanyId(c.getId()));
        profiles.save(p);
        audit.logAs(email, "RECRUITER_SIGNUP", p.getCompanyName());
        return sendCode(p);
    }

    @Transactional
    public Map<String, Object> resend(String email) {
        RecruiterProfile p = profiles.findByEmailIgnoreCase(email == null ? "" : email.trim())
                .filter(x -> x.getStatus() == Enums.RecruiterStatus.PENDING_EMAIL)
                .orElseThrow(() -> bad("No sign-up is waiting for verification with this email"));
        if (p.getCodeSentAt() != null && p.getCodeSentAt().isAfter(LocalDateTime.now().minusSeconds(60)))
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Please wait a minute before asking for another code");
        return sendCode(p);
    }

    private Map<String, Object> sendCode(RecruiterProfile p) {
        String code = String.format("%06d", random.nextInt(1_000_000));
        p.setCodeHash(encoder.encode(code));
        p.setCodeExpiresAt(LocalDateTime.now().plusMinutes(15));
        p.setCodeSentAt(LocalDateTime.now());
        p.setCodeAttempts(0);
        profiles.save(p);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("email", p.getEmail());
        out.put("status", p.getStatus());
        if (send(p.getEmail(), "Your PlaceHub verification code: " + code, "Hello " + p.getContactName() + ",\n\nYour code to verify your company email for the "
                + "PCCOE placement portal is " + code + ". It expires in 15 minutes.\n\nIf you did not sign up, ignore this email.\n\nTraining & Placement Cell")) return out;
        if (devShowCode) {
            log.warn("Mail server not configured - DEVELOPMENT recruiter code for {} is {}", p.getEmail(), code);
            out.put("devCode", code);
            return out;
        }
        throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Email sending is not set up on the server. Contact the placement cell.");
    }

    @Transactional(noRollbackFor = ResponseStatusException.class)
    public Map<String, Object> verify(String email, String code) {
        RecruiterProfile p = profiles.findByEmailIgnoreCase(email == null ? "" : email.trim())
                .filter(x -> x.getStatus() == Enums.RecruiterStatus.PENDING_EMAIL)
                .orElseThrow(() -> bad("No sign-up is waiting for verification with this email"));
        if (p.getCodeExpiresAt() == null || p.getCodeExpiresAt().isBefore(LocalDateTime.now())) throw bad("The code has expired. Ask for a new one.");
        if (p.getCodeAttempts() >= 5) throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Too many wrong codes. Ask for a new one.");
        if (code == null || !encoder.matches(code.trim(), p.getCodeHash())) {
            p.setCodeAttempts(p.getCodeAttempts() + 1);
            profiles.save(p);
            throw bad("That code is not right");
        }
        p.setCodeHash(null);
        p.setEmailVerifiedAt(LocalDateTime.now());
        p.setStatus(Enums.RecruiterStatus.PENDING_APPROVAL);
        profiles.save(p);
        audit.logAs(p.getEmail(), "RECRUITER_EMAIL_VERIFIED", p.getCompanyName());
        return Map.of("status", p.getStatus(), "email", p.getEmail());
    }

    // ------------------------------------------------------------------ placement cell review

    public List<Map<String, Object>> listForAdmin() {
        List<Map<String, Object>> out = new ArrayList<>();
        for (RecruiterProfile p : profiles.findAllByOrderByCreatedAtDesc()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("profile", p);
            m.put("company", p.getCompanyId() == null ? null : companies.findById(p.getCompanyId()).orElse(null));
            m.put("lastLoginAt", users.findById(p.getUserId()).map(User::getLastLoginAt).orElse(null));
            out.add(m);
        }
        return out;
    }

    /** Approve and link to an existing company, or create the company from the name the recruiter gave. */
    @Transactional
    public RecruiterProfile approve(Long id, Long companyId, String by) {
        RecruiterProfile p = profiles.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (p.getStatus() == Enums.RecruiterStatus.PENDING_EMAIL) throw bad("The recruiter hasn't verified their email yet");
        Company c = companyId != null ? companies.findById(companyId).orElseThrow(() -> bad("Company not found"))
                : companies.findByNameIgnoreCase(p.getCompanyName()).orElseGet(() -> {
                    Company n = new Company();
                    n.setName(p.getCompanyName());
                    n.setWebsite(p.getWebsite());
                    return companies.save(n);
                });
        p.setCompanyId(c.getId());
        p.setStatus(Enums.RecruiterStatus.APPROVED);
        p.setReviewedBy(by);
        p.setReviewedAt(LocalDateTime.now());
        profiles.save(p);
        users.findById(p.getUserId()).ifPresent(u -> { u.setActive(true); users.save(u); });
        audit.logAs(by, "RECRUITER_APPROVED", p.getEmail() + " -> " + c.getName());
        send(p.getEmail(), "Your PlaceHub recruiter account is approved", "Hello " + p.getContactName() + ",\n\nThe PCCOE Training & Placement cell approved your account for "
                + c.getName() + ". You can now log in with " + p.getEmail() + ", submit job notification forms and manage your applicants.\n\nTraining & Placement Cell");
        return p;
    }

    @Transactional
    public RecruiterProfile setStatus(Long id, Enums.RecruiterStatus status, String note, String by) {
        RecruiterProfile p = profiles.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (status != Enums.RecruiterStatus.REJECTED && status != Enums.RecruiterStatus.DISABLED) throw bad("Use approve to activate an account");
        p.setStatus(status);
        p.setReviewNote(clip(note, 1000));
        p.setReviewedBy(by);
        p.setReviewedAt(LocalDateTime.now());
        profiles.save(p);
        users.findById(p.getUserId()).ifPresent(u -> { u.setActive(false); users.save(u); });
        audit.logAs(by, "RECRUITER_" + status, p.getEmail() + (note == null ? "" : " (" + note + ")"));
        return p;
    }

    // ------------------------------------------------------------------ the recruiter's own data

    public RecruiterProfile profileOf(User u) {
        RecruiterProfile p = profiles.findByUserId(u.getId()).orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN));
        if (p.getStatus() != Enums.RecruiterStatus.APPROVED || p.getCompanyId() == null) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Account not approved");
        return p;
    }

    public Company companyOf(User u) {
        return companies.findById(profileOf(u).getCompanyId()).orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN));
    }

    public Opportunity ownDrive(User u, Long id) {
        Opportunity o = opportunityService.get(id);
        if (!o.getCompany().getId().equals(companyOf(u).getId())) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Drive not found");
        return o;
    }

    public Application ownApplication(User u, Long id) {
        Application a = applicationRepo.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        ownDrive(u, a.getOpportunity().getId());
        return a;
    }

    public Map<String, Object> dashboard(User u) {
        Company c = companyOf(u);
        List<Map<String, Object>> drives = new ArrayList<>();
        for (Opportunity o : opportunities.findByCompanyIdOrderByCreatedAtDesc(c.getId())) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("opportunity", o);
            m.put("displayStatus", opportunityService.displayStatus(o));
            m.put("stage", stage(o));
            List<Application> apps = applicationRepo.findByOpportunityIdOrderByAppliedAtAsc(o.getId());
            m.put("applications", apps.size());
            m.put("shortlisted", apps.stream().filter(a -> a.getStatus() != Enums.ApplicationStatus.REGISTERED && a.getStatus() != Enums.ApplicationStatus.REJECTED).count());
            m.put("selected", apps.stream().filter(a -> a.getStatus() == Enums.ApplicationStatus.SELECTED || a.getStatus() == Enums.ApplicationStatus.JOINED).count());
            drives.add(m);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("company", c);
        out.put("profile", profileOf(u));
        out.put("drives", drives);
        return out;
    }

    /** What the recruiter sees for a drive's state. */
    static String stage(Opportunity o) {
        if (o.getStatus() == Enums.OpportunityStatus.DRAFT || o.getStatus() == Enums.OpportunityStatus.SCHEDULED)
            return o.getSource() == Enums.OpportunitySource.RECRUITER ? "UNDER_REVIEW" : "DRAFT";
        return o.getStatus().name();
    }

    /** Job notification form: becomes a DRAFT drive that the placement cell reviews and publishes. */
    @Transactional
    public Opportunity submitJnf(User u, Opportunity in) {
        Company c = companyOf(u);
        Opportunity o = new Opportunity();
        o.setCompany(c);
        o.setRole(in.getRole());
        o.setDescription(in.getDescription());
        o.setJobType(in.getJobType() == null ? Enums.JobType.FULL_TIME : in.getJobType());
        o.setWorkMode(in.getWorkMode() == null ? Enums.WorkMode.ON_SITE : in.getWorkMode());
        o.setPackageLpa(in.getPackageLpa());
        o.setPackageMaxLpa(in.getPackageMaxLpa());
        o.setStipendPerMonth(in.getStipendPerMonth());
        o.setDuration(in.getDuration());
        o.setPpoAvailable(in.isPpoAvailable());
        o.setPpoPackageLpa(in.getPpoPackageLpa());
        o.setLocation(in.getLocation());
        o.setVacancies(in.getVacancies());
        o.setEligibleDepartments(in.getEligibleDepartments());
        o.setEligibleCourses(in.getEligibleCourses());
        o.setEligiblePassoutYears(in.getEligiblePassoutYears());
        o.setMinCgpa(in.getMinCgpa());
        o.setMinPercentage(in.getMinPercentage());
        o.setMaxBacklogs(in.getMaxBacklogs());
        o.setActiveBacklogsAllowed(in.getActiveBacklogsAllowed());
        o.setBondDetails(in.getBondDetails());
        o.setOtherRequirements(in.getOtherRequirements());
        o.setDriveDate(in.getDriveDate());
        o.setRegistrationDeadline(in.getRegistrationDeadline());
        o.setJoiningDate(in.getJoiningDate());
        o.setCompanyRegistrationLink(in.getCompanyRegistrationLink());
        o.setInstructions(in.getInstructions());
        o.setRegistrationQuestions(in.getRegistrationQuestions());
        o.setContactPerson(u.getDisplayName());
        o.setContactEmail(u.getEmail());
        o.setRecruiterNote(clip(in.getRecruiterNote(), 2000));
        o.setStatus(Enums.OpportunityStatus.DRAFT);
        Opportunity saved = opportunityService.save(null, o);
        saved.setSource(Enums.OpportunitySource.RECRUITER);
        saved.setSubmittedByUserId(u.getId());
        saved = opportunities.save(saved);
        audit.logAs(u.getUsername(), "JNF_SUBMITTED", c.getName() + " - " + saved.getRole() + " (#" + saved.getId() + ")");
        return saved;
    }

    public Map<String, Object> drive(User u, Long id) {
        Opportunity o = ownDrive(u, id);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("opportunity", o);
        m.put("stage", stage(o));
        m.put("displayStatus", opportunityService.displayStatus(o));
        boolean visible = o.getStatus() != Enums.OpportunityStatus.DRAFT && o.getStatus() != Enums.OpportunityStatus.SCHEDULED;
        m.put("eligibleStudents", visible ? opportunityService.eligibleStudents(o).size() : 0);
        m.put("applications", visible ? applications.forOpportunity(id) : List.of());
        audit.logAs(u.getUsername(), "RECRUITER_VIEW_APPLICANTS", o.getCompany().getName() + " - " + o.getRole());
        return m;
    }

    @Transactional
    public Application setStatus(User u, Long applicationId, Enums.ApplicationStatus status, String remarks) {
        Application a = ownApplication(u, applicationId);
        if (status == null || !RECRUITER_STATUSES.contains(status)) throw bad("Choose a round or a result");
        audit.logAs(u.getUsername(), "RECRUITER_STATUS", a.getStudent().getPrn() + " -> " + status);
        return applications.updateStatus(applicationId, status, remarks, null);
    }

    public record ResultImport(int rows, int updated, List<String> errors) {}

    /** Results sheet with columns PRN (or Student ID) and Status [, Remarks]. Only applicants of this drive are touched. */
    @Transactional
    public ResultImport importResults(User u, Long driveId, MultipartFile file) {
        Opportunity o = ownDrive(u, driveId);
        List<Map<String, String>> rows;
        try { rows = Csv.readWithHeader(file.getInputStream()); } catch (Exception e) { throw bad("Could not read the CSV file"); }
        Map<String, Application> byPrn = new HashMap<>();
        for (Application a : applicationRepo.findByOpportunityIdOrderByAppliedAtAsc(o.getId())) byPrn.put(a.getStudent().getPrn().toUpperCase(Locale.ROOT), a);
        int updated = 0, line = 1;
        List<String> errors = new ArrayList<>();
        for (Map<String, String> r : rows) {
            line++;
            String prn = Optional.ofNullable(r.get("prn")).orElse(r.get("studentid"));
            String st = r.get("status");
            if (prn == null || st == null) { errors.add("Row " + line + ": PRN and Status are required"); continue; }
            Application a = byPrn.get(prn.trim().toUpperCase(Locale.ROOT));
            if (a == null) { errors.add("Row " + line + ": " + prn + " did not register for this drive"); continue; }
            Enums.ApplicationStatus s = parseStatus(st);
            if (s == null || !RECRUITER_STATUSES.contains(s)) { errors.add("Row " + line + ": unknown status \"" + st + "\""); continue; }
            if (s != a.getStatus()) { applications.updateStatus(a.getId(), s, r.get("remarks"), null); updated++; }
        }
        audit.logAs(u.getUsername(), "RECRUITER_RESULTS", o.getCompany().getName() + " - " + o.getRole() + ": " + updated + " updated");
        return new ResultImport(rows.size(), updated, errors);
    }

    static Enums.ApplicationStatus parseStatus(String s) {
        String k = s.trim().toUpperCase(Locale.ROOT).replace(' ', '_').replace('-', '_');
        return switch (k) {
            case "SHORTLISTED", "SHORTLIST", "CLEARED" -> Enums.ApplicationStatus.SHORTLISTED;
            case "TEST", "APTITUDE", "ONLINE_TEST" -> Enums.ApplicationStatus.TEST;
            case "TECHNICAL_INTERVIEW", "TECHNICAL", "TI" -> Enums.ApplicationStatus.TECHNICAL_INTERVIEW;
            case "HR_INTERVIEW", "HR" -> Enums.ApplicationStatus.HR_INTERVIEW;
            case "SELECTED", "OFFER", "OFFERED", "PLACED" -> Enums.ApplicationStatus.SELECTED;
            case "REJECTED", "NOT_SELECTED", "NOT_SHORTLISTED" -> Enums.ApplicationStatus.REJECTED;
            case "WAITLISTED", "WAITLIST", "ON_HOLD" -> Enums.ApplicationStatus.WAITLISTED;
            default -> null;
        };
    }

    // ------------------------------------------------------------------ helpers

    private boolean send(String to, String subject, String text) {
        JavaMailSender sender = mail.getIfAvailable();
        if (sender == null) return false;
        try {
            if (mailBudget != null) mailBudget.recordCode();
            SimpleMailMessage m = new SimpleMailMessage();
            m.setFrom(from);
            m.setTo(to);
            m.setSubject(subject);
            m.setText(text);
            sender.send(m);
            if (mailBudget != null) mailBudget.recordResult(true, null);
            return true;
        } catch (Exception e) {
            log.error("Could not email {}: {}", to, e.getMessage());
            if (mailBudget != null) mailBudget.recordResult(false, e.getMessage());
            return false;
        }
    }

    private static ResponseStatusException bad(String m) { return new ResponseStatusException(HttpStatus.BAD_REQUEST, m); }
    private static boolean blank(String s) { return s == null || s.isBlank(); }
    private static String clip(String s, int n) { return s == null ? null : s.trim().length() > n ? s.trim().substring(0, n) : s.trim(); }
}
