package com.pccoe.placement.service;

import com.pccoe.placement.model.EmailCode;
import com.pccoe.placement.model.Student;
import com.pccoe.placement.repo.EmailCodeRepository;
import com.pccoe.placement.repo.StudentRepository;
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
import org.springframework.web.server.ResponseStatusException;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.*;

/**
 * Proves a student owns a college email address (only the configured domains, e.g. pccoepune.org)
 * by sending a 6-digit code. Codes are hashed, expire after a few minutes, allow 5 attempts,
 * and sending is rate-limited (1 per minute, 6 per hour).
 */
@Service
public class EmailVerificationService {
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private MailBudget mailBudget;
    private static final Logger log = LoggerFactory.getLogger(EmailVerificationService.class);
    private static final int MAX_ATTEMPTS = 5;

    private final EmailCodeRepository codes;
    private final StudentRepository students;
    private final PasswordEncoder encoder;
    private final ObjectProvider<JavaMailSender> mailSender;
    private final List<String> domains;
    private final long expiryMinutes;
    private final boolean devShowCode;
    private final String from;
    private final SecureRandom random = new SecureRandom();

    public EmailVerificationService(EmailCodeRepository codes, StudentRepository students, PasswordEncoder encoder,
                                    ObjectProvider<JavaMailSender> mailSender,
                                    @Value("${app.auth.allowed-email-domains}") String domains,
                                    @Value("${app.auth.otp-expiry-minutes}") long expiryMinutes,
                                    @Value("${app.auth.dev-show-code}") boolean devShowCode,
                                    @Value("${app.mail-from}") String from) {
        this.codes = codes;
        this.students = students;
        this.encoder = encoder;
        this.mailSender = mailSender;
        this.domains = Arrays.stream(domains.split(",")).map(d -> d.trim().toLowerCase(Locale.ROOT).replaceFirst("^@", ""))
                .filter(d -> !d.isEmpty()).toList();
        this.expiryMinutes = expiryMinutes;
        this.devShowCode = devShowCode;
        this.from = from;
    }

    public List<String> allowedDomains() {
        return domains;
    }

    public boolean allowed(String email) {
        if (email == null) return false;
        String e = email.trim().toLowerCase(Locale.ROOT);
        if (!e.matches("[a-z0-9._%+-]+@[a-z0-9.-]+\\.[a-z]{2,}")) return false;
        String domain = e.substring(e.indexOf('@') + 1);
        return domains.isEmpty() || domains.contains(domain);
    }

    public static String mask(String email) {
        if (email == null || !email.contains("@")) return email;
        String[] p = email.split("@", 2);
        String user = p[0].length() <= 2 ? p[0].charAt(0) + "*" : p[0].substring(0, 2) + "*".repeat(Math.max(1, p[0].length() - 3)) + p[0].charAt(p[0].length() - 1);
        return user + "@" + p[1];
    }

    /** Sends a code; returns the code itself only in development when no mail server is configured. */
    @Transactional
    public Optional<String> sendCode(Student s, String rawEmail) {
        String email = rawEmail == null ? "" : rawEmail.trim().toLowerCase(Locale.ROOT);
        if (!allowed(email))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Use your college email address ending in @" + String.join(" or @", domains));
        students.findByCollegeEmailIgnoreCase(email).filter(o -> !o.getId().equals(s.getId())).ifPresent(o -> {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This email is already linked to another student account. Contact the placement cell.");
        });
        LocalDateTime now = LocalDateTime.now();
        codes.findFirstByStudentIdAndUsedFalseOrderByCreatedAtDesc(s.getId()).ifPresent(last -> {
            if (last.getCreatedAt().isAfter(now.minusSeconds(60)))
                throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Please wait a minute before asking for another code");
        });
        if (codes.countByStudentIdAndCreatedAtAfter(s.getId(), now.minusHours(1)) >= 6)
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Too many codes requested. Try again in an hour.");

        String code = String.format("%06d", random.nextInt(1_000_000));
        // Invalidate older codes
        codes.findFirstByStudentIdAndUsedFalseOrderByCreatedAtDesc(s.getId()).ifPresent(c -> { c.setUsed(true); codes.save(c); });
        EmailCode c = new EmailCode();
        c.setStudentId(s.getId());
        c.setEmail(email);
        c.setCodeHash(encoder.encode(code));
        c.setExpiresAt(now.plusMinutes(expiryMinutes));
        codes.save(c);

        JavaMailSender sender = mailSender.getIfAvailable();
        if (sender != null) {
            try {
                if (mailBudget != null) mailBudget.recordCode();
                SimpleMailMessage m = new SimpleMailMessage();
                m.setFrom(from);
                m.setTo(email);
                m.setSubject("Your placement portal code: " + code);
                m.setText("Hi " + s.getName() + ",\n\nYour verification code is " + code + ". It expires in " + expiryMinutes
                        + " minutes.\n\nIf you did not try to sign in to the placement portal, ignore this email.\n\nTraining & Placement Cell");
                sender.send(m);
                if (mailBudget != null) mailBudget.recordResult(true, null);
                return Optional.empty();
            } catch (Exception e) {
                if (mailBudget != null) mailBudget.recordResult(false, e.getMessage());
                log.error("Could not send verification email to {}: {}", email, e.getMessage());
                throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "The code could not be emailed right now. Try again shortly.");
            }
        }
        if (devShowCode) {
            log.warn("Mail server not configured - DEVELOPMENT verification code for {} is {}", email, code);
            return Optional.of(code);
        }
        throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Email sending is not set up on the server. Contact the placement cell.");
    }

    /** Checks the code; on success links the college email to the student. */
    @Transactional(noRollbackFor = ResponseStatusException.class)
    public Student verify(Student s, String rawEmail, String code) {
        String email = rawEmail == null ? "" : rawEmail.trim().toLowerCase(Locale.ROOT);
        EmailCode c = codes.findFirstByStudentIdAndUsedFalseOrderByCreatedAtDesc(s.getId())
                .filter(x -> x.getEmail().equals(email))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Ask for a new code first"));
        if (c.getExpiresAt().isBefore(LocalDateTime.now())) {
            c.setUsed(true);
            codes.save(c);
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "This code has expired. Ask for a new one.");
        }
        if (c.getAttempts() >= MAX_ATTEMPTS) {
            c.setUsed(true);
            codes.save(c);
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Too many wrong attempts. Ask for a new code.");
        }
        if (code == null || !code.trim().matches("\\d{6}") || !encoder.matches(code.trim(), c.getCodeHash())) {
            c.setAttempts(c.getAttempts() + 1);
            codes.save(c);
            int left = MAX_ATTEMPTS - c.getAttempts();
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, left > 0 ? "That code is not right. " + left + " attempts left." : "Too many wrong attempts. Ask for a new code.");
        }
        c.setUsed(true);
        codes.save(c);
        s.setCollegeEmail(email);
        s.setEmailVerifiedAt(LocalDateTime.now());
        return students.save(s);
    }
}
