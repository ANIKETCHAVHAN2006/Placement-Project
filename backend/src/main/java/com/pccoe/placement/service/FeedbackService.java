package com.pccoe.placement.service;

import com.pccoe.placement.model.*;
import com.pccoe.placement.repo.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Company feedback after a drive. The placement cell sends the company a private link (valid 30 days, one reminder
 * after 5 days); companies with a recruiter account can also answer in the portal. Ratings are 1-5. Quotes appear on the
 * public "Recruit from PCCOE" page only if the company allowed it and the placement cell approved it.
 */
@Service
public class FeedbackService {
    private static final Logger log = LoggerFactory.getLogger(FeedbackService.class);
    public static final List<String> CRITERIA = List.of("technical", "communication", "aptitude", "attitude", "arrangements", "coordination", "hospitality", "overall");
    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("d MMM yyyy");

    private final DriveFeedbackRepository repo;
    private final OpportunityRepository opportunities;
    private final ApplicationRepository applications;
    private final AuditService audit;
    private final ObjectProvider<JavaMailSender> mail;
    private final SettingsService settings;
    private final String from;
    private final String publicUrl;
    @Autowired(required = false) private MailBudget budget;

    public FeedbackService(DriveFeedbackRepository repo, OpportunityRepository opportunities, ApplicationRepository applications, AuditService audit,
                           ObjectProvider<JavaMailSender> mail, SettingsService settings,
                           @Value("${app.mail-from}") String from, @Value("${app.public-url:http://localhost:5173}") String publicUrl) {
        this.repo = repo;
        this.opportunities = opportunities;
        this.applications = applications;
        this.audit = audit;
        this.mail = mail;
        this.settings = settings;
        this.from = from;
        this.publicUrl = publicUrl.replaceAll("/+$", "");
    }

    static String sha256(String s) {
        try {
            byte[] d = MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(d);
        } catch (Exception e) { throw new IllegalStateException(e); }
    }
    private static ResponseStatusException bad(String m) { return new ResponseStatusException(HttpStatus.BAD_REQUEST, m); }
    private static String trim(String s, int max) { if (s == null) return null; s = s.trim(); return s.isEmpty() ? null : s.length() > max ? s.substring(0, max) : s; }
    private String college() { return settings.get(SettingsService.COLLEGE_NAME, "PCCOE"); }

    /** The drive's last scheduled event (or its creation date), to know when it's over. */
    public static LocalDateTime lastEvent(Opportunity o) {
        return Stream.of(o.getDriveDate(), o.getAptitudeTestDate(), o.getTechnicalTestDate(), o.getGroupDiscussionDate(),
                o.getTechnicalInterviewDate(), o.getHrInterviewDate(), o.getPresentationDate()).filter(Objects::nonNull)
                .max(Comparator.naturalOrder()).orElse(null);
    }

    private DriveFeedback forDrive(Opportunity o) {
        return repo.findByOpportunityId(o.getId()).orElseGet(() -> {
            DriveFeedback f = new DriveFeedback();
            f.setOpportunityId(o.getId());
            f.setCompanyId(o.getCompany().getId());
            return f;
        });
    }

    // ------------------------------------------------------------------ asking

    /** Creates a fresh link (an earlier one stops working) and emails it. The link is also returned so it can be shared by hand. */
    @Transactional
    public Map<String, Object> request(Long opportunityId, String email, User staff) {
        Opportunity o = opportunities.findById(opportunityId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        String to = trim(email, 200);
        if (to != null && !EMAIL.matcher(to).matches()) throw bad("That email address doesn't look right");
        DriveFeedback f = forDrive(o);
        if (f.getSubmittedAt() != null) throw new ResponseStatusException(HttpStatus.CONFLICT, "The company has already sent its feedback for this drive");
        String token = newToken(f);
        f.setRequestedAt(LocalDateTime.now());
        f.setRequestedBy(staff.getUsername());
        f.setSentTo(to);
        f.setReminderSentAt(null);
        repo.save(f);
        String link = publicUrl + "/feedback/" + token;
        boolean emailed = to != null && send(to, "Feedback on your campus drive at " + college() + ": " + o.getRole(), body(o, link, false));
        audit.logAs(staff.getUsername(), "FEEDBACK_REQUESTED", o.getCompany().getName() + (to == null ? " (link only)" : " -> " + to + (emailed ? "" : " (email not sent)")));
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("link", link);
        m.put("emailed", emailed);
        m.put("expiresAt", f.getExpiresAt());
        return m;
    }

    private String newToken(DriveFeedback f) {
        byte[] b = new byte[32];
        RANDOM.nextBytes(b);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(b);
        f.setTokenHash(sha256(token));
        f.setExpiresAt(LocalDateTime.now().plusDays(30));
        return token;
    }

    private String body(Opportunity o, String link, boolean reminder) {
        LocalDateTime last = lastEvent(o);
        return "Hello" + (o.getContactPerson() == null ? "" : " " + o.getContactPerson()) + ",\n\n"
                + (reminder ? "A gentle reminder: we'd still value your feedback" : "Thank you for recruiting")
                + " at " + college() + " for the " + o.getRole() + " role" + (last == null ? "" : " (" + last.format(DAY) + ")") + ".\n\n"
                + "Could you spend about three minutes telling us how our students did and how the day was organised? "
                + "It helps us prepare next year's students and plan your next visit.\n\n"
                + link + "\n\n"
                + (reminder ? "This link replaces the one we sent earlier. " : "") + "It works for 30 days and doesn't need a login.\n\n"
                + "Training & Placement Cell, " + college() + "\n";
    }

    private boolean send(String to, String subject, String text) {
        JavaMailSender sender = mail.getIfAvailable();
        if (sender == null) return false;
        if (budget != null && !budget.tryReserve(MailBudget.Kind.NORMAL)) return false;
        try {
            SimpleMailMessage m = new SimpleMailMessage();
            m.setFrom(from);
            m.setTo(to);
            m.setSubject(subject);
            m.setText(text);
            sender.send(m);
            if (budget != null) budget.recordResult(true, null);
            return true;
        } catch (Exception e) {
            log.warn("Could not email feedback request to {}: {}", to, e.getMessage());
            if (budget != null) budget.recordResult(false, e.getMessage());
            return false;
        }
    }

    /** One reminder, 5 days after the request, if there's no answer yet. */
    @Scheduled(cron = "0 15 11 * * *", zone = "Asia/Kolkata")
    @Transactional
    public int sendReminders() { return sendReminders(LocalDateTime.now()); }

    @Transactional
    public int sendReminders(LocalDateTime now) {
        int n = 0;
        for (DriveFeedback f : repo.findBySubmittedAtIsNullAndRequestedAtIsNotNull()) {
            if (f.getReminderSentAt() != null || f.getSentTo() == null || f.getRequestedAt().isAfter(now.minusDays(5))) continue;
            Opportunity o = opportunities.findById(f.getOpportunityId()).orElse(null);
            if (o == null) continue;
            String token = newToken(f);
            f.setReminderSentAt(now);
            repo.save(f);
            if (send(f.getSentTo(), "Reminder: feedback on your campus drive at " + college(), body(o, publicUrl + "/feedback/" + token, true))) n++;
        }
        if (n > 0) log.info("Sent {} feedback reminders", n);
        return n;
    }

    // ------------------------------------------------------------------ answering

    private DriveFeedback byToken(String token) {
        DriveFeedback f = token == null || token.length() > 100 ? null : repo.findByTokenHash(sha256(token)).orElse(null);
        if (f == null || f.getExpiresAt() == null || f.getExpiresAt().isBefore(LocalDateTime.now()))
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "This feedback link has expired or was replaced by a newer one. Please ask the placement cell for a new link.");
        return f;
    }

    private Map<String, Object> formInfo(DriveFeedback f) {
        Opportunity o = opportunities.findById(f.getOpportunityId()).orElseThrow();
        LocalDateTime last = lastEvent(o);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("college", college());
        m.put("company", o.getCompany().getName());
        m.put("role", o.getRole());
        m.put("driveDate", last);
        m.put("selected", applications.findByOpportunityIdOrderByAppliedAtAsc(o.getId()).stream()
                .filter(a -> a.getStatus() == Enums.ApplicationStatus.SELECTED || a.getStatus() == Enums.ApplicationStatus.JOINED).count());
        m.put("submittedAt", f.getSubmittedAt());
        m.put("contactPerson", o.getContactPerson());
        return m;
    }

    public Map<String, Object> publicForm(String token) { return formInfo(byToken(token)); }

    @Transactional
    public Map<String, Object> submitByLink(String token, DriveFeedback in) {
        DriveFeedback f = byToken(token);
        fill(f, in, "LINK");
        f.setTokenHash(null);   // the link is used up
        repo.save(f);
        audit.logAs("company", "FEEDBACK_RECEIVED", opportunities.findById(f.getOpportunityId()).map(o -> o.getCompany().getName()).orElse("?") + " (link)");
        return formInfo(f);
    }

    public Map<String, Object> forRecruiter(Opportunity o) {
        DriveFeedback f = forDrive(o);
        Map<String, Object> m = formInfo(f);
        if (f.getSubmittedAt() != null) m.put("feedback", f);
        return m;
    }

    @Transactional
    public Map<String, Object> submitByRecruiter(Opportunity o, DriveFeedback in, User u) {
        DriveFeedback f = forDrive(o);
        fill(f, in, "PORTAL");
        f.setTokenHash(null);
        repo.save(f);
        audit.logAs(u.getUsername(), "FEEDBACK_RECEIVED", o.getCompany().getName() + " (portal)");
        return forRecruiter(o);
    }

    private static Integer rating(Integer v, String name, boolean required) {
        if (v == null) { if (required) throw bad("Please give an overall rating"); return null; }
        if (v < 1 || v > 5) throw bad("Ratings go from 1 to 5 (" + name + ")");
        return v;
    }

    private static void fill(DriveFeedback f, DriveFeedback in, String via) {
        if (f.getSubmittedAt() != null) throw new ResponseStatusException(HttpStatus.CONFLICT, "Feedback for this drive has already been received. Thank you!");
        f.setTechnical(rating(in.getTechnical(), "technical", false));
        f.setCommunication(rating(in.getCommunication(), "communication", false));
        f.setAptitude(rating(in.getAptitude(), "aptitude", false));
        f.setAttitude(rating(in.getAttitude(), "attitude", false));
        f.setArrangements(rating(in.getArrangements(), "arrangements", false));
        f.setCoordination(rating(in.getCoordination(), "coordination", false));
        f.setHospitality(rating(in.getHospitality(), "hospitality", false));
        f.setOverall(rating(in.getOverall(), "overall", true));
        String wr = in.getWouldReturn();
        f.setWouldReturn(wr != null && List.of("YES", "MAYBE", "NO").contains(wr) ? wr : null);
        f.setHiresNextYear(in.getHiresNextYear() == null ? null : Math.max(0, Math.min(10000, in.getHiresNextYear())));
        f.setStrengths(trim(in.getStrengths(), 2000));
        f.setSkillsGap(trim(in.getSkillsGap(), 2000));
        f.setArrangementComments(trim(in.getArrangementComments(), 2000));
        f.setSuggestions(trim(in.getSuggestions(), 2000));
        f.setRespondentName(trim(in.getRespondentName(), 150));
        f.setRespondentRole(trim(in.getRespondentRole(), 150));
        f.setQuote(trim(in.getQuote(), 500));
        f.setAllowQuote(in.isAllowQuote() && f.getQuote() != null);
        f.setQuoteApproved(false);
        f.setSubmittedAt(LocalDateTime.now());
        f.setSubmittedVia(via);
    }

    // ------------------------------------------------------------------ placement cell

    private Map<String, Object> row(DriveFeedback f, Opportunity o) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("feedback", f);
        m.put("opportunityId", o.getId());
        m.put("company", o.getCompany().getName());
        m.put("companyId", o.getCompany().getId());
        m.put("role", o.getRole());
        m.put("driveDate", lastEvent(o));
        return m;
    }

    /** Status for one drive (drive page card). */
    public Map<String, Object> forDriveAdmin(Long opportunityId) {
        Opportunity o = opportunities.findById(opportunityId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        DriveFeedback f = repo.findByOpportunityId(opportunityId).orElse(null);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("feedback", f);
        m.put("contactEmail", o.getContactEmail());
        m.put("over", lastEvent(o) != null && lastEvent(o).isBefore(LocalDateTime.now()));
        return m;
    }

    /**
     * Everything for the Company feedback page: averages, per-company averages, all answers, links waiting for an
     * answer, and finished drives (last 120 days) nobody has asked yet.
     */
    public Map<String, Object> overview() {
        Map<Long, Opportunity> opp = new HashMap<>();
        opportunities.findAll().forEach(o -> opp.put(o.getId(), o));
        List<DriveFeedback> done = repo.findBySubmittedAtIsNotNullOrderBySubmittedAtDesc();
        Map<String, Object> avg = new LinkedHashMap<>();
        for (String c : CRITERIA) avg.put(c, average(done, c));
        Map<Long, List<DriveFeedback>> byCompany = new LinkedHashMap<>();
        for (DriveFeedback f : done) byCompany.computeIfAbsent(f.getCompanyId(), k -> new ArrayList<>()).add(f);
        List<Map<String, Object>> companies = new ArrayList<>();
        for (var e : byCompany.entrySet()) {
            Opportunity any = opp.get(e.getValue().get(0).getOpportunityId());
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("companyId", e.getKey());
            m.put("company", any == null ? "?" : any.getCompany().getName());
            m.put("responses", e.getValue().size());
            for (String c : CRITERIA) m.put(c, average(e.getValue(), c));
            m.put("wouldReturn", e.getValue().get(0).getWouldReturn());
            companies.add(m);
        }
        List<Map<String, Object>> answers = done.stream().filter(f -> opp.containsKey(f.getOpportunityId())).map(f -> row(f, opp.get(f.getOpportunityId()))).toList();
        LocalDateTime now = LocalDateTime.now();
        List<Map<String, Object>> waiting = repo.findBySubmittedAtIsNullAndRequestedAtIsNotNull().stream().filter(f -> opp.containsKey(f.getOpportunityId()))
                .map(f -> { Map<String, Object> m = row(f, opp.get(f.getOpportunityId())); m.put("expired", f.getExpiresAt() == null || f.getExpiresAt().isBefore(now)); return m; }).toList();
        Set<Long> asked = new HashSet<>();
        repo.findAll().forEach(f -> { if (f.getRequestedAt() != null || f.getSubmittedAt() != null) asked.add(f.getOpportunityId()); });
        List<Map<String, Object>> notAsked = new ArrayList<>();
        for (Opportunity o : opp.values()) {
            LocalDateTime last = lastEvent(o);
            if (asked.contains(o.getId()) || last == null || last.isAfter(now) || last.isBefore(now.minusDays(120))) continue;
            if (o.getStatus() == Enums.OpportunityStatus.DRAFT || applications.findByOpportunityIdOrderByAppliedAtAsc(o.getId()).isEmpty()) continue;
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("opportunityId", o.getId());
            m.put("company", o.getCompany().getName());
            m.put("role", o.getRole());
            m.put("driveDate", last);
            m.put("contactEmail", o.getContactEmail());
            notAsked.add(m);
        }
        notAsked.sort(Comparator.comparing((Map<String, Object> m) -> (LocalDateTime) m.get("driveDate")).reversed());
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("averages", avg);
        out.put("responses", done.size());
        out.put("wouldReturn", Map.of("YES", done.stream().filter(f -> "YES".equals(f.getWouldReturn())).count(),
                "MAYBE", done.stream().filter(f -> "MAYBE".equals(f.getWouldReturn())).count(),
                "NO", done.stream().filter(f -> "NO".equals(f.getWouldReturn())).count()));
        out.put("hiresNextYear", done.stream().map(DriveFeedback::getHiresNextYear).filter(Objects::nonNull).mapToInt(Integer::intValue).sum());
        out.put("companies", companies);
        out.put("answers", answers);
        out.put("waiting", waiting);
        out.put("notAsked", notAsked);
        return out;
    }

    static Double average(List<DriveFeedback> list, String criterion) {
        double[] v = list.stream().map(f -> switch (criterion) {
            case "technical" -> f.getTechnical(); case "communication" -> f.getCommunication(); case "aptitude" -> f.getAptitude();
            case "attitude" -> f.getAttitude(); case "arrangements" -> f.getArrangements(); case "coordination" -> f.getCoordination();
            case "hospitality" -> f.getHospitality(); default -> f.getOverall();
        }).filter(Objects::nonNull).mapToDouble(Integer::doubleValue).toArray();
        if (v.length == 0) return null;
        return Math.round(Arrays.stream(v).average().orElse(0) * 10) / 10.0;
    }

    @Transactional
    public DriveFeedback approveQuote(Long id, boolean approve, User staff) {
        DriveFeedback f = repo.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (approve && (!f.isAllowQuote() || f.getQuote() == null)) throw bad("The company didn't allow this to be quoted");
        f.setQuoteApproved(approve);
        f.setQuoteApprovedBy(approve ? staff.getUsername() : null);
        repo.save(f);
        audit.logAs(staff.getUsername(), approve ? "QUOTE_APPROVED" : "QUOTE_REMOVED", "feedback #" + id);
        return f;
    }

    /** Approved quotes for the public recruit page: company, respondent's role (not their name), quote. */
    public List<Map<String, Object>> publicQuotes() {
        List<Map<String, Object>> out = new ArrayList<>();
        for (DriveFeedback f : repo.findByQuoteApprovedTrueOrderBySubmittedAtDesc()) {
            if (!f.isAllowQuote() || f.getQuote() == null) continue;
            Opportunity o = opportunities.findById(f.getOpportunityId()).orElse(null);
            if (o == null) continue;
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("company", o.getCompany().getName());
            m.put("role", f.getRespondentRole());
            m.put("quote", f.getQuote());
            out.add(m);
            if (out.size() >= 6) break;
        }
        return out;
    }
}
