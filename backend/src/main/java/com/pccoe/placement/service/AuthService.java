package com.pccoe.placement.service;

import com.pccoe.placement.erp.ErpClient;
import com.pccoe.placement.erp.ErpStudentProfile;
import com.pccoe.placement.model.Enums;
import com.pccoe.placement.model.RecruiterProfile;
import com.pccoe.placement.model.Student;
import com.pccoe.placement.model.User;
import com.pccoe.placement.repo.StudentRepository;
import com.pccoe.placement.repo.UserRepository;
import com.pccoe.placement.security.GoogleTokenVerifier;
import com.pccoe.placement.security.JwtService;
import com.pccoe.placement.security.LoginLimiter;
import com.pccoe.placement.security.Totp;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.*;

/**
 * All sign-in paths. A path either needs another step (returns a short-lived step token, never a login) or
 * completes (Result.user set) - the controller then starts a server-side session and sets the httpOnly cookie.
 * <ul>
 *   <li>Students: ERP PRN + password, then (first time) prove a @pccoepune.org email by code or Google;
 *       afterwards "Sign in with Google" works directly.</li>
 *   <li>Staff: username + password (or linked college Google account), then a 6-digit authenticator code.
 *       Two-step login is mandatory for staff unless app.auth.staff-mfa-required=false.</li>
 * </ul>
 */
@Service
public class AuthService {
    private static final String P_EMAIL = "email-verify";
    private static final String P_MFA = "mfa:";
    private static final String P_MFA_SETUP = "mfa-setup";
    private static final SecureRandom RANDOM = new SecureRandom();

    private final ErpClient erp;
    private final StudentRepository students;
    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final JwtService jwt;
    private final AuditService audit;
    private final EmailVerificationService emailVerification;
    private final LoginLimiter limiter;
    private final GoogleTokenVerifier google;
    private final StorageService crypto;
    private final boolean requireVerification;
    private final boolean codeEveryLogin;
    private final boolean staffMfaRequired;

    public AuthService(ErpClient erp, StudentRepository students, UserRepository users, PasswordEncoder encoder,
                       JwtService jwt, AuditService audit, EmailVerificationService emailVerification,
                       LoginLimiter limiter, GoogleTokenVerifier google, StorageService crypto,
                       @Value("${app.auth.require-email-verification}") boolean requireVerification,
                       @Value("${app.auth.code-on-every-login}") boolean codeEveryLogin,
                       @Value("${app.auth.staff-mfa-required:true}") boolean staffMfaRequired) {
        this.erp = erp;
        this.students = students;
        this.users = users;
        this.encoder = encoder;
        this.jwt = jwt;
        this.audit = audit;
        this.emailVerification = emailVerification;
        this.limiter = limiter;
        this.google = google;
        this.crypto = crypto;
        this.requireVerification = requireVerification;
        this.codeEveryLogin = codeEveryLogin;
        this.staffMfaRequired = staffMfaRequired;
    }

    /** body = response for a pending step; user/method set when sign-in is complete. */
    public record Result(Map<String, Object> body, User user, String method) {
        static Result step(Map<String, Object> body) { return new Result(body, null, null); }
        static Result done(User u, String method) { return new Result(new LinkedHashMap<>(), u, method); }
        static Result done(User u, String method, Map<String, Object> extra) { return new Result(extra, u, method); }
    }

    // ================================================================== students

    /** Student login through the college ERP. The ERP password is never stored. */
    @Transactional(noRollbackFor = ResponseStatusException.class)
    public Result studentLogin(String prn, String password, String ip) {
        if (prn == null || prn.isBlank() || password == null || password.isBlank())
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "PRN and password are required");
        String id = prn.trim();
        limiter.check(id, ip);
        Optional<ErpStudentProfile> profile = erp.authenticate(id, password);
        if (profile.isEmpty()) {
            limiter.failure(id, ip);
            audit.logAs(id, "LOGIN_FAILED", "student, ip " + ip);
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid ERP credentials");
        }
        limiter.success(id);
        Student s = syncStudent(profile.get());
        User u = studentUser(s);
        if (requireVerification && (!s.isEmailVerified() || codeEveryLogin)) return Result.step(emailStep(u, s));
        return Result.done(u, "ERP");
    }

    private Student syncStudent(ErpStudentProfile p) {
        Student s = students.findByPrnIgnoreCase(p.prn()).orElseGet(Student::new);
        s.setPrn(p.prn());
        s.setName(p.name());
        s.setEmail(p.email());
        s.setMobile(p.mobile());
        s.setCollege(p.college());
        s.setDepartment(p.department());
        s.setCourse(p.course());
        s.setCurrentYear(p.currentYear());
        s.setPassoutYear(p.passoutYear());
        s.setBatch(p.batch());
        s.setCgpa(p.cgpa());
        s.setPercentage(p.percentage());
        s.setTotalBacklogs(p.totalBacklogs() == null ? 0 : p.totalBacklogs());
        s.setActiveBacklogs(p.activeBacklogs() == null ? 0 : p.activeBacklogs());
        s.setDiplomaHolder(Boolean.TRUE.equals(p.diplomaHolder()));
        s.setGender(p.gender());
        if (p.photoUrl() != null) s.setPhotoUrl(p.photoUrl());
        s.setErpSyncedAt(LocalDateTime.now());
        return students.save(s);
    }

    private User studentUser(Student s) {
        User u = users.findByUsernameIgnoreCase(s.getPrn()).orElseGet(() -> {
            User nu = new User();
            nu.setUsername(s.getPrn());
            nu.setRole(Enums.Role.STUDENT);
            return nu;
        });
        if (u.getRole() != Enums.Role.STUDENT)
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Account conflict, contact the placement cell");
        u.setStudent(s);
        u.setDisplayName(s.getName());
        return users.save(u);
    }

    /** ERP password was correct; the student must still prove they own a college email (or enter the login code). */
    private Map<String, Object> emailStep(User u, Student s) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("verificationRequired", true);
        m.put("verificationToken", jwt.issue(u.getId(), u.getUsername(), "STUDENT", 20, P_EMAIL));
        m.put("allowedDomains", emailVerification.allowedDomains());
        m.put("googleEnabled", google.enabled());
        m.put("name", s.getName());
        if (s.isEmailVerified()) {
            m.put("mode", "LOGIN_CODE");
            m.put("email", s.getCollegeEmail());
            m.put("maskedEmail", EmailVerificationService.mask(s.getCollegeEmail()));
            try {
                emailVerification.sendCode(s, s.getCollegeEmail()).ifPresent(code -> m.put("devCode", code));
                m.put("codeSent", true);
            } catch (ResponseStatusException e) {
                m.put("codeSent", false);
                m.put("sendError", e.getReason());
            }
        } else {
            m.put("mode", "VERIFY_EMAIL");
            if (emailVerification.allowed(s.getEmail())) m.put("suggestedEmail", s.getEmail());
        }
        return m;
    }

    private User fromStepToken(String token, String purposePrefix) {
        Claims c;
        try {
            c = jwt.parse(token == null ? "" : token);
        } catch (JwtException | IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "This sign-in step expired. Log in again.");
        }
        String purpose = c.get("purpose", String.class);
        if (purpose == null || !purpose.startsWith(purposePrefix))
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid sign-in step");
        User u = users.findById(Long.valueOf(c.getSubject()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid sign-in step"));
        if (!u.isActive()) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "This account is disabled");
        return u;
    }

    private static String purpose(JwtService jwt, String token) {
        try { return jwt.parse(token).get("purpose", String.class); } catch (Exception e) { return ""; }
    }

    @Transactional
    public Map<String, Object> sendEmailCode(String token, String email) {
        User u = fromStepToken(token, P_EMAIL);
        Student s = requireStudent(u);
        String target = s.isEmailVerified() ? s.getCollegeEmail() : email;
        Map<String, Object> m = new LinkedHashMap<>();
        emailVerification.sendCode(s, target).ifPresent(code -> m.put("devCode", code));
        m.put("sent", true);
        m.put("maskedEmail", EmailVerificationService.mask(target));
        return m;
    }

    @Transactional(noRollbackFor = ResponseStatusException.class)
    public Result verifyEmailCode(String token, String email, String code) {
        User u = fromStepToken(token, P_EMAIL);
        Student s = requireStudent(u);
        boolean first = !s.isEmailVerified();
        emailVerification.verify(s, s.isEmailVerified() ? s.getCollegeEmail() : email, code);
        if (first) audit.logAs(u.getUsername(), "EMAIL_VERIFIED", s.getCollegeEmail());
        return Result.done(u, first ? "ERP+EMAIL_VERIFIED" : "ERP+EMAIL_CODE");
    }

    /** Student proves their college email with Google instead of a code (after ERP login). */
    @Transactional
    public Result verifyEmailWithGoogle(String token, String credential) {
        User u = fromStepToken(token, P_EMAIL);
        Student s = requireStudent(u);
        GoogleTokenVerifier.GoogleIdentity g = google.verify(credential);
        if (s.isEmailVerified() && !s.getCollegeEmail().equalsIgnoreCase(g.email()))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Use the Google account " + EmailVerificationService.mask(s.getCollegeEmail()));
        students.findByCollegeEmailIgnoreCase(g.email()).filter(o -> !o.getId().equals(s.getId())).ifPresent(o -> {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This Google account is already linked to another student");
        });
        users.findByGoogleSub(g.subject()).filter(o -> !o.getId().equals(u.getId())).ifPresent(o -> {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This Google account is already linked to another user");
        });
        boolean first = !s.isEmailVerified();
        s.setCollegeEmail(g.email());
        s.setEmailVerifiedAt(LocalDateTime.now());
        students.save(s);
        u.setGoogleSub(g.subject());
        users.save(u);
        if (first) audit.logAs(u.getUsername(), "EMAIL_VERIFIED", g.email() + " (Google)");
        return Result.done(u, "ERP+GOOGLE");
    }

    private static Student requireStudent(User u) {
        if (u.getStudent() == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid sign-in step");
        return u.getStudent();
    }

    // ================================================================== Google sign-in

    @Transactional(noRollbackFor = ResponseStatusException.class)
    public Result googleLogin(String credential, String ip) {
        GoogleTokenVerifier.GoogleIdentity g = google.verify(credential);
        limiter.check(g.email(), ip);
        User u = users.findByGoogleSub(g.subject())
                .or(() -> students.findByCollegeEmailIgnoreCase(g.email()).flatMap(s -> users.findByStudentId(s.getId())))
                .or(() -> users.findByEmailIgnoreCase(g.email()).filter(x -> x.getRole() != Enums.Role.STUDENT))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "No account is linked to " + g.email() + " yet. Students: log in once with your ERP PRN and password. "
                                + "Placement cell staff: link Google from Account security after logging in."));
        if (!u.isActive()) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "This account is disabled");
        if (u.getGoogleSub() == null) { u.setGoogleSub(g.subject()); users.save(u); }
        if (u.getStudent() != null) {
            // Keep CGPA / backlogs current; Google sign-in does not need the ERP password.
            erp.fetchProfile(u.getStudent().getPrn()).ifPresent(this::syncStudent);
            return Result.done(u, "GOOGLE");
        }
        return staffSecondStep(u, "GOOGLE");
    }

    // ================================================================== staff

    @org.springframework.beans.factory.annotation.Autowired
    private com.pccoe.placement.repo.RecruiterProfileRepository recruiterProfiles;
    @org.springframework.beans.factory.annotation.Autowired
    private com.pccoe.placement.repo.CompanyRepository companyRepo;

    @Transactional(noRollbackFor = ResponseStatusException.class)
    public Result staffLogin(String username, String password, String ip) {
        String name = username == null ? "" : username.trim();
        limiter.check(name, ip);
        Optional<User> found = users.findByUsernameIgnoreCase(name)
                .filter(x -> x.getRole() != Enums.Role.STUDENT && x.isActive())
                .filter(x -> x.getPasswordHash() != null && encoder.matches(password == null ? "" : password, x.getPasswordHash()));
        if (found.isEmpty()) {
            // Correct password on a company account that isn't active yet: say why (only after the password matched).
            Optional<User> waiting = users.findByUsernameIgnoreCase(name)
                    .filter(x -> x.getRole() == Enums.Role.RECRUITER && !x.isActive())
                    .filter(x -> x.getPasswordHash() != null && encoder.matches(password == null ? "" : password, x.getPasswordHash()));
            if (waiting.isPresent() && recruiterProfiles != null) {
                Enums.RecruiterStatus st = recruiterProfiles.findByUserId(waiting.get().getId()).map(RecruiterProfile::getStatus).orElse(Enums.RecruiterStatus.DISABLED);
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, switch (st) {
                    case PENDING_EMAIL -> "Verify your email first. Use the sign-up page to get a new code.";
                    case PENDING_APPROVAL -> "Your company account is waiting for approval by the placement cell. You'll get an email when it's approved.";
                    case REJECTED -> "Your company account request was not approved. Contact the placement cell.";
                    default -> "This account is disabled. Contact the placement cell.";
                });
            }
            limiter.failure(name, ip);
            audit.logAs(name, "LOGIN_FAILED", "staff, ip " + ip);
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid username or password");
        }
        limiter.success(name);
        return staffSecondStep(found.get(), "PASSWORD");
    }

    private Result staffSecondStep(User u, String firstFactor) {
        if (u.isTotpEnabled()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("mfaRequired", true);
            m.put("mfaToken", jwt.issue(u.getId(), u.getUsername(), u.getRole().name(), 10, P_MFA + firstFactor));
            m.put("name", u.getDisplayName());
            return Result.step(m);
        }
        if (staffMfaRequired) {
            Map<String, Object> m = new LinkedHashMap<>(newPendingSecret(u));
            m.put("mfaSetupRequired", true);
            m.put("mfaToken", jwt.issue(u.getId(), u.getUsername(), u.getRole().name(), 15, P_MFA_SETUP + ":" + firstFactor));
            m.put("name", u.getDisplayName());
            return Result.step(m);
        }
        return Result.done(u, firstFactor);
    }

    private Map<String, Object> newPendingSecret(User u) {
        String secret = Totp.newSecret();
        u.setTotpPendingSecret(crypto.encryptText(secret));
        users.save(u);
        return Map.of("secret", secret, "otpauthUri", Totp.otpauthUri("PlaceHub PCCOE", u.getUsername(), secret));
    }

    @Transactional(noRollbackFor = ResponseStatusException.class)
    public Result mfaVerify(String token, String code, String recoveryCode, String ip) {
        String first = purpose(jwt, token).replaceFirst("^" + P_MFA, "");
        User u = fromStepToken(token, P_MFA);
        String key = "mfa:" + u.getUsername();
        limiter.check(key, ip);
        if (recoveryCode != null && !recoveryCode.isBlank()) {
            if (!useRecoveryCode(u, recoveryCode)) {
                limiter.failure(key, ip);
                audit.logAs(u.getUsername(), "MFA_FAILED", "backup code, ip " + ip);
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "That backup code is not valid or was already used");
            }
            limiter.success(key);
            Map<String, Object> extra = new LinkedHashMap<>();
            extra.put("recoveryCodesLeft", recoveryCount(u));
            return Result.done(u, first + "+BACKUP_CODE", extra);
        }
        long step = Totp.verify(crypto.decryptText(u.getTotpSecret()), code, u.getTotpLastStep());
        if (step < 0) {
            limiter.failure(key, ip);
            audit.logAs(u.getUsername(), "MFA_FAILED", "authenticator code, ip " + ip);
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "That code is not right. Check the time on your phone and try the newest code.");
        }
        limiter.success(key);
        u.setTotpLastStep(step);
        users.save(u);
        return Result.done(u, first + "+TOTP");
    }

    /** First staff login: confirm the authenticator app with a code; returns one-time backup codes. */
    @Transactional(noRollbackFor = ResponseStatusException.class)
    public Result mfaSetupConfirm(String token, String code, String ip) {
        String first = purpose(jwt, token).replaceFirst("^" + P_MFA_SETUP + ":?", "");
        User u = fromStepToken(token, P_MFA_SETUP);
        String key = "mfa:" + u.getUsername();
        limiter.check(key, ip);
        Map<String, Object> extra = enableMfa(u, code, key, ip);
        return Result.done(u, (first.isEmpty() ? "PASSWORD" : first) + "+TOTP", extra);
    }

    private Map<String, Object> enableMfa(User u, String code, String key, String ip) {
        if (u.getTotpPendingSecret() == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Start the set-up again");
        String secret = crypto.decryptText(u.getTotpPendingSecret());
        long step = Totp.verify(secret, code, 0);
        if (step < 0) {
            limiter.failure(key, ip);
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "That code is not right. Enter the 6-digit code currently shown in your app.");
        }
        limiter.success(key);
        u.setTotpSecret(u.getTotpPendingSecret());
        u.setTotpPendingSecret(null);
        u.setTotpEnabled(true);
        u.setTotpLastStep(step);
        u.setMfaEnabledAt(LocalDateTime.now());
        List<String> codes = newRecoveryCodes(u);
        users.save(u);
        audit.logAs(u.getUsername(), "MFA_ENABLED", "authenticator app");
        Map<String, Object> extra = new LinkedHashMap<>();
        extra.put("recoveryCodes", codes);
        return extra;
    }

    private List<String> newRecoveryCodes(User u) {
        String alphabet = "abcdefghjkmnpqrstuvwxyz23456789";
        List<String> plain = new ArrayList<>();
        List<String> hashes = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            StringBuilder b = new StringBuilder();
            for (int j = 0; j < 8; j++) {
                if (j == 4) b.append('-');
                b.append(alphabet.charAt(RANDOM.nextInt(alphabet.length())));
            }
            plain.add(b.toString());
            hashes.add(encoder.encode(b.toString()));
        }
        u.setRecoveryCodes(String.join("\n", hashes));
        return plain;
    }

    private boolean useRecoveryCode(User u, String code) {
        if (u.getRecoveryCodes() == null || u.getRecoveryCodes().isBlank()) return false;
        String c = code.trim().toLowerCase(Locale.ROOT).replace(" ", "");
        if (c.length() == 8) c = c.substring(0, 4) + "-" + c.substring(4);
        List<String> hashes = new ArrayList<>(Arrays.asList(u.getRecoveryCodes().split("\n")));
        for (Iterator<String> it = hashes.iterator(); it.hasNext(); ) {
            if (encoder.matches(c, it.next())) {
                it.remove();
                u.setRecoveryCodes(String.join("\n", hashes));
                users.save(u);
                audit.logAs(u.getUsername(), "MFA_BACKUP_CODE_USED", hashes.size() + " left");
                return true;
            }
        }
        return false;
    }

    private static int recoveryCount(User u) {
        return u.getRecoveryCodes() == null || u.getRecoveryCodes().isBlank() ? 0 : u.getRecoveryCodes().split("\n").length;
    }

    // ================================================================== account security (logged in)

    public Map<String, Object> securityInfo(User u) {
        Map<String, Object> m = new LinkedHashMap<>();
        boolean staff = u.getRole() != Enums.Role.STUDENT;
        m.put("staff", staff);
        m.put("mfaEnabled", u.isTotpEnabled());
        m.put("mfaRequired", staff && staffMfaRequired);
        m.put("mfaEnabledAt", u.getMfaEnabledAt());
        m.put("recoveryCodesLeft", recoveryCount(u));
        m.put("googleEnabled", google.enabled());
        m.put("googleLinked", u.getGoogleSub() != null);
        m.put("googleEmail", u.getStudent() != null ? u.getStudent().getCollegeEmail() : u.getEmail());
        m.put("allowedDomains", emailVerification.allowedDomains());
        return m;
    }

    @Transactional
    public Map<String, Object> startMfaSetup(User u) {
        if (u.getRole() == Enums.Role.STUDENT) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Two-step login with an app is for staff accounts");
        if (u.isTotpEnabled()) throw new ResponseStatusException(HttpStatus.CONFLICT, "Two-step login is already on");
        return newPendingSecret(u);
    }

    @Transactional(noRollbackFor = ResponseStatusException.class)
    public Map<String, Object> confirmMfaSetup(User u, String code, String ip) {
        String key = "mfa:" + u.getUsername();
        limiter.check(key, ip);
        return enableMfa(u, code, key, ip);
    }

    @Transactional(noRollbackFor = ResponseStatusException.class)
    public Map<String, Object> regenerateRecoveryCodes(User u, String code, String ip) {
        if (!u.isTotpEnabled()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Turn on two-step login first");
        String key = "mfa:" + u.getUsername();
        limiter.check(key, ip);
        long step = Totp.verify(crypto.decryptText(u.getTotpSecret()), code, u.getTotpLastStep());
        if (step < 0) {
            limiter.failure(key, ip);
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "That code is not right");
        }
        u.setTotpLastStep(step);
        List<String> codes = newRecoveryCodes(u);
        users.save(u);
        audit.log("MFA_BACKUP_CODES_RENEWED", u.getUsername());
        return Map.of("recoveryCodes", codes);
    }

    /** Links the signed-in user's college Google account for "Sign in with Google". */
    @Transactional
    public Map<String, Object> linkGoogle(User u, String credential) {
        GoogleTokenVerifier.GoogleIdentity g = google.verify(credential);
        users.findByGoogleSub(g.subject()).filter(o -> !o.getId().equals(u.getId())).ifPresent(o -> {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This Google account is linked to another user");
        });
        if (u.getStudent() != null) {
            Student s = u.getStudent();
            if (s.isEmailVerified() && !s.getCollegeEmail().equalsIgnoreCase(g.email()))
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Use the Google account for " + s.getCollegeEmail());
            students.findByCollegeEmailIgnoreCase(g.email()).filter(o -> !o.getId().equals(s.getId())).ifPresent(o -> {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "This email belongs to another student");
            });
            s.setCollegeEmail(g.email());
            if (s.getEmailVerifiedAt() == null) s.setEmailVerifiedAt(LocalDateTime.now());
            students.save(s);
        } else {
            users.findByEmailIgnoreCase(g.email()).filter(o -> !o.getId().equals(u.getId())).ifPresent(o -> {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "This email is used by another staff account");
            });
            u.setEmail(g.email());
        }
        u.setGoogleSub(g.subject());
        users.save(u);
        audit.log("GOOGLE_LINKED", u.getUsername() + " -> " + g.email());
        return securityInfo(u);
    }

    @Transactional
    public void changePassword(User u, String current, String next) {
        if (u.getRole() == Enums.Role.STUDENT)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Students change their password in the college ERP");
        if (u.getPasswordHash() == null || !encoder.matches(current == null ? "" : current, u.getPasswordHash()))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Current password is incorrect");
        if (next == null || next.length() < 10 || !next.matches(".*[A-Za-z].*") || !next.matches(".*\\d.*"))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Use at least 10 characters with letters and numbers");
        if (encoder.matches(next, u.getPasswordHash()))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a password different from the current one");
        u.setPasswordHash(encoder.encode(next));
        users.save(u);
        audit.log("PASSWORD_CHANGE", u.getUsername());
    }

    public void recordLogin(User u, String method, String ip) {
        u.setLastLoginAt(LocalDateTime.now());
        users.save(u);
        audit.logAs(u.getUsername(), "LOGIN", method + ", ip " + ip);
    }

    public Map<String, Object> me(User u) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", u.getId());
        m.put("username", u.getUsername());
        m.put("role", u.getRole());
        m.put("displayName", u.getDisplayName());
        if (u.getDepartment() != null) m.put("department", u.getDepartment());
        if (u.getCollege() != null && u.getRole() != Enums.Role.STUDENT) m.put("college", u.getCollege());
        if (u.getStudent() != null) {
            m.put("student", u.getStudent());
            m.put("privacyNoticeAccepted", PrivacyService.NOTICE_VERSION.equals(u.getStudent().getConsentVersion()));
            m.put("alumnus", AlumniService.isAlumnus(u.getStudent()));
        }
        if (u.getRole() != Enums.Role.STUDENT) m.put("mfaEnabled", u.isTotpEnabled());
        if (u.getRole() == Enums.Role.RECRUITER && recruiterProfiles != null)
            recruiterProfiles.findByUserId(u.getId()).flatMap(p -> p.getCompanyId() == null ? Optional.empty() : companyRepo.findById(p.getCompanyId()))
                    .ifPresent(c -> m.put("company", Map.of("id", c.getId(), "name", c.getName())));
        return m;
    }
}
