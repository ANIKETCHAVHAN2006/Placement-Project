package com.pccoe.placement.service;

import com.pccoe.placement.model.*;
import com.pccoe.placement.repo.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Data for the public website: placement record (aggregates only), recruiters, the placed-students wall
 * (only students who opted in, and never packages), and the "Recruit from PCCOE" enquiry form.
 */
@Service
public class PublicSiteService {
    static final Set<Enums.JobType> JOBS = EnumSet.of(Enums.JobType.FULL_TIME, Enums.JobType.APPRENTICESHIP, Enums.JobType.INTERNSHIP_PPO);
    static final Set<Enums.PlacementStatus> NOT_SEEKING = EnumSet.of(Enums.PlacementStatus.HIGHER_STUDIES, Enums.PlacementStatus.OPTED_OUT);

    private final StudentRepository students;
    private final PlacementRepository placements;
    private final CompanyRepository companies;
    private final OpportunityRepository opportunities;
    private final RecruiterEnquiryRepository enquiries;
    private final AuditService audit;

    public PublicSiteService(StudentRepository students, PlacementRepository placements, CompanyRepository companies,
                             OpportunityRepository opportunities, RecruiterEnquiryRepository enquiries, AuditService audit) {
        this.students = students;
        this.placements = placements;
        this.companies = companies;
        this.opportunities = opportunities;
        this.enquiries = enquiries;
        this.audit = audit;
    }

    public record Stats(int students, int placed, Double placementPercent, int offers, int companies, Double highestLpa, Double averageLpa, Double medianLpa, int internships) {}

    /** Placement record for one pass-out batch (default: the latest batch with results), plus the trend across batches. */
    @Transactional(readOnly = true)
    public Map<String, Object> record(Integer batch) {
        List<Student> all = students.findAll();
        List<Placement> ps = placements.findAll();
        TreeSet<Integer> batches = new TreeSet<>(Comparator.reverseOrder());
        ps.stream().map(Placement::getPassoutYear).filter(Objects::nonNull).forEach(batches::add);
        int thisYear = LocalDate.now().getYear();
        // A batch whose student list was imported counts even before any placement is recorded (it shows 0%, not
        // another year's figures). Batches more than a year away are not shown.
        all.stream().map(Student::getPassoutYear).filter(Objects::nonNull).filter(y -> y <= thisYear + 1).forEach(batches::add);
        if (batches.isEmpty()) return Map.of("batches", List.of());
        // Default to the latest batch that has graduated; batches still being placed are listed and marked in progress.
        int b = batch != null && batches.contains(batch) ? batch : batches.stream().filter(y -> y <= thisYear).findFirst().orElse(batches.first());

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("batches", new ArrayList<>(batches));
        out.put("batch", b);
        out.put("inProgress", b > thisYear);
        out.put("currentYear", thisYear);
        out.put("summary", stats(all, ps, b, null));
        List<Map<String, Object>> depts = new ArrayList<>();
        all.stream().filter(s -> Objects.equals(s.getPassoutYear(), b)).map(Student::getDepartment).filter(Objects::nonNull).distinct().sorted().forEach(d -> {
            Stats st = stats(all, ps, b, d);
            if (st.students() == 0 && st.placed() == 0) return;
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("department", d);
            m.put("stats", st);
            depts.add(m);
        });
        out.put("departments", depts);
        List<Map<String, Object>> trend = new ArrayList<>();
        for (Integer y : batches.descendingSet()) {
            Stats st = stats(all, ps, y, null);
            Map<String, Object> t = new LinkedHashMap<>();
            t.put("batch", y);
            t.put("placementPercent", st.placementPercent());
            t.put("medianLpa", st.medianLpa());
            t.put("highestLpa", st.highestLpa());
            t.put("placed", st.placed());
            trend.add(t);
        }
        out.put("trend", trend);
        Map<String, Long> topRecruiters = ps.stream().filter(p -> Objects.equals(p.getPassoutYear(), b) && JOBS.contains(p.getJobType()))
                .collect(Collectors.groupingBy(Placement::getCompanyName, Collectors.counting()));
        out.put("topRecruiters", topRecruiters.entrySet().stream().sorted(Map.Entry.<String, Long>comparingByValue().reversed()).limit(8)
                .map(e -> Map.of("company", e.getKey(), "offers", e.getValue())).toList());
        out.put("updatedAt", LocalDateTime.now());
        return out;
    }

    public static Stats stats(List<Student> all, List<Placement> ps, int batch, String dept) {
        List<Student> pool = all.stream().filter(s -> Objects.equals(s.getPassoutYear(), batch))
                .filter(s -> dept == null || dept.equals(s.getDepartment())).filter(s -> !NOT_SEEKING.contains(s.getPlacementStatus())).toList();
        List<Placement> mine = ps.stream().filter(p -> Objects.equals(p.getPassoutYear(), batch)).filter(p -> dept == null || dept.equals(p.getDepartment())).toList();
        List<Placement> jobs = mine.stream().filter(p -> JOBS.contains(p.getJobType())).toList();
        Map<String, Double> best = new HashMap<>();
        for (Placement p : jobs) {
            String key = p.getPrn() != null ? p.getPrn() : p.getStudentName();
            double pkg = p.getPackageLpa() == null ? 0 : p.getPackageLpa();
            best.merge(key, pkg, Math::max);
        }
        List<Double> pk = best.values().stream().filter(v -> v > 0).sorted().toList();
        // Without the batch's student list the percentage can't be known, so it is left empty rather than shown as 100%.
        int studentsCount = pool.size();
        Double pct = pool.isEmpty() ? null : Math.round(1000.0 * Math.min(best.size(), pool.size()) / pool.size()) / 10.0;
        Double median = pk.isEmpty() ? null : pk.size() % 2 == 1 ? pk.get(pk.size() / 2) : (pk.get(pk.size() / 2 - 1) + pk.get(pk.size() / 2)) / 2;
        return new Stats(studentsCount, best.size(), pct, jobs.size(), (int) jobs.stream().map(p -> p.getCompanyName().toLowerCase()).distinct().count(),
                pk.isEmpty() ? null : pk.get(pk.size() - 1), pk.isEmpty() ? null : round(pk.stream().mapToDouble(d -> d).average().orElse(0)),
                median == null ? null : round(median), (int) mine.stream().filter(p -> p.getJobType() == Enums.JobType.INTERNSHIP).count());
    }

    private static double round(double d) { return Math.round(d * 100) / 100.0; }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> recruiters() {
        Map<String, Long> hires = placements.findAll().stream().collect(Collectors.groupingBy(p -> p.getCompanyName().toLowerCase(), Collectors.counting()));
        Set<Long> withDrives = new HashSet<>();
        opportunities.findAll().stream().filter(o -> o.getStatus() != Enums.OpportunityStatus.DRAFT).forEach(o -> withDrives.add(o.getCompany().getId()));
        List<Map<String, Object>> out = new ArrayList<>();
        for (Company c : companies.findAll()) {
            long h = hires.getOrDefault(c.getName().toLowerCase(), 0L);
            if (h == 0 && !withDrives.contains(c.getId())) continue;
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("name", c.getName());
            m.put("logoUrl", c.getLogoUrl());
            m.put("industry", c.getIndustry());
            m.put("hires", h);
            out.add(m);
        }
        out.sort(Comparator.comparing((Map<String, Object> m) -> -((Long) m.get("hires"))).thenComparing(m -> (String) m.get("name")));
        return out;
    }

    /** Only students who opted in; only name, branch, company and role (no package, PRN or photo). */
    @Transactional(readOnly = true)
    public List<Map<String, Object>> gallery() {
        List<Map<String, Object>> out = new ArrayList<>();
        for (Placement p : placements.findByShowInGalleryTrueOrderByCreatedAtDesc()) {
            if (p.getStudent() == null || !p.getStudent().isPublicGalleryConsent() || !JOBS.contains(p.getJobType())) continue;
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("name", p.getStudentName());
            m.put("department", p.getDepartment());
            m.put("company", p.getCompanyName());
            m.put("logoUrl", p.getCompany() == null ? null : p.getCompany().getLogoUrl());
            m.put("role", p.getRole());
            m.put("batch", p.getPassoutYear());
            out.add(m);
            if (out.size() >= 200) break;
        }
        return out;
    }

    public record Enquiry(String companyName, String contactName, String email, String phone, String roles, String hires, String message, String website2) {}

    @Transactional
    public Map<String, Object> enquiry(Enquiry e, String ip) {
        if (e.website2() != null && !e.website2().isBlank()) return Map.of("ok", true);   // honeypot: bots fill hidden fields
        if (enquiries.countByIpAndCreatedAtAfter(ip, LocalDateTime.now().minusHours(1)) >= 5)
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Too many messages from this network. Please try again later or email the placement cell.");
        if (blank(e.companyName()) || blank(e.contactName()) || blank(e.email())) throw bad("Company, your name and email are required");
        String email = e.email().trim().toLowerCase(Locale.ROOT);
        if (!email.matches("[^@\\s]+@[^@\\s]+\\.[a-z]{2,}")) throw bad("Enter a valid email");
        RecruiterEnquiry r = new RecruiterEnquiry();
        r.setCompanyName(clip(e.companyName(), 200));
        r.setContactName(clip(e.contactName(), 120));
        r.setEmail(clip(email, 200));
        r.setPhone(clip(e.phone(), 30));
        r.setRoles(clip(e.roles(), 300));
        r.setHires(clip(e.hires(), 30));
        r.setMessage(clip(e.message(), 2000));
        r.setIp(ip);
        enquiries.save(r);
        audit.logAs(email, "RECRUITER_ENQUIRY", r.getCompanyName());
        return Map.of("ok", true);
    }

    public List<RecruiterEnquiry> allEnquiries() { return enquiries.findAllByOrderByCreatedAtDesc(); }

    @Transactional
    public RecruiterEnquiry updateEnquiry(Long id, String status, String note, String by) {
        RecruiterEnquiry r = enquiries.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (!Set.of("NEW", "CONTACTED", "CLOSED").contains(status)) throw bad("Unknown status");
        r.setStatus(status);
        if (note != null) r.setNote(clip(note, 1000));
        audit.logAs(by, "ENQUIRY_" + status, r.getCompanyName());
        return enquiries.save(r);
    }

    private static boolean blank(String s) { return s == null || s.isBlank(); }
    private static String clip(String s, int n) { return s == null || s.isBlank() ? null : s.trim().length() > n ? s.trim().substring(0, n) : s.trim(); }
    private static ResponseStatusException bad(String m) { return new ResponseStatusException(HttpStatus.BAD_REQUEST, m); }
}
