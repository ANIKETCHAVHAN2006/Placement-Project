package com.pccoe.placement.service;

import com.pccoe.placement.i18n.LocalizedText;
import com.pccoe.placement.i18n.Msg;
import com.pccoe.placement.model.*;
import com.pccoe.placement.repo.*;
import com.pccoe.placement.util.Csv;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

@Service
public class PlacementService {
    private final PlacementRepository placements;
    private final StudentRepository students;
    private final CompanyRepository companies;
    private final OpportunityRepository opportunities;
    private final ApplicationRepository applications;
    private final NotificationService notifications;
    private final AuditService audit;

    public PlacementService(PlacementRepository placements, StudentRepository students, CompanyRepository companies,
                            OpportunityRepository opportunities, ApplicationRepository applications,
                            NotificationService notifications, AuditService audit) {
        this.placements = placements;
        this.students = students;
        this.companies = companies;
        this.opportunities = opportunities;
        this.applications = applications;
        this.notifications = notifications;
        this.audit = audit;
    }

    public static String academicYear(LocalDate d) {
        int y = d.getMonthValue() >= 6 ? d.getYear() : d.getYear() - 1;
        return y + "-" + String.format("%02d", (y + 1) % 100);
    }

    /** Called when an application is marked SELECTED / JOINED. Idempotent per student+company+role. */
    @Transactional
    public Placement recordFromApplication(Application a) {
        Student s = a.getStudent();
        Opportunity o = a.getOpportunity();
        if (placements.existsByPrnIgnoreCaseAndCompanyNameIgnoreCaseAndRoleIgnoreCase(s.getPrn(), o.getCompany().getName(), o.getRole()))
            return null;
        Placement p = new Placement();
        p.setStudent(s);
        p.setPrn(s.getPrn());
        p.setStudentName(s.getName());
        p.setDepartment(s.getDepartment());
        p.setCollege(s.getCollege());
        p.setPassoutYear(s.getPassoutYear());
        p.setCompany(o.getCompany());
        p.setCompanyName(o.getCompany().getName());
        p.setOpportunityId(o.getId());
        p.setRole(o.getRole());
        p.setJobType(o.getJobType());
        p.setPackageLpa(o.getPackageLpa());
        p.setStipendPerMonth(o.getStipendPerMonth());
        p.setLocation(o.getLocation());
        p.setJoiningDate(o.getJoiningDate());
        p.setPlacementYear(LocalDate.now().getYear());
        p.setAcademicYear(academicYear(LocalDate.now()));
        placements.save(p);
        updateStudentStatus(s, o.getJobType());
        return p;
    }

    /** Records the placement when a student accepts an offer. Idempotent per student+company+role. */
    @Transactional
    public Placement recordFromOffer(Offer o) {
        Student s = o.getStudent();
        if (placements.existsByPrnIgnoreCaseAndCompanyNameIgnoreCaseAndRoleIgnoreCase(s.getPrn(), o.getCompanyName(), o.getRole())) {
            updateStudentStatus(s, o.getJobType());
            return null;
        }
        Placement p = new Placement();
        p.setStudent(s);
        p.setPrn(s.getPrn());
        p.setStudentName(s.getName());
        p.setDepartment(s.getDepartment());
        p.setCollege(s.getCollege());
        p.setPassoutYear(s.getPassoutYear());
        p.setCompany(o.getCompanyId() == null ? null : companies.findById(o.getCompanyId()).orElse(null));
        p.setCompanyName(o.getCompanyName());
        p.setOpportunityId(o.getOpportunityId());
        p.setRole(o.getRole());
        p.setJobType(o.getJobType());
        p.setPackageLpa(o.getPackageLpa());
        p.setStipendPerMonth(o.getStipendPerMonth());
        p.setLocation(o.getLocation());
        p.setJoiningDate(o.getJoiningDate());
        p.setPlacementYear(LocalDate.now().getYear());
        p.setAcademicYear(academicYear(LocalDate.now()));
        placements.save(p);
        updateStudentStatus(s, o.getJobType());
        audit.log("PLACEMENT_CREATE", s.getPrn() + " @ " + o.getCompanyName() + " (offer accepted)");
        return p;
    }

    /** Undo the placement of an accepted offer that was later withdrawn. */
    @Transactional
    public void removeForOffer(Offer o) {
        Student s = o.getStudent();
        List<Placement> mine = placements.findByStudent_IdOrderByCreatedAtDesc(s.getId());
        mine.stream().filter(p -> o.getCompanyName().equalsIgnoreCase(p.getCompanyName()) && o.getRole().equalsIgnoreCase(String.valueOf(p.getRole())))
                .forEach(placements::delete);
        List<Placement> left = placements.findByStudent_IdOrderByCreatedAtDesc(s.getId());
        boolean stillPlaced = left.stream().anyMatch(p -> p.getJobType() == Enums.JobType.FULL_TIME || p.getJobType() == Enums.JobType.APPRENTICESHIP);
        s.setPlacementStatus(stillPlaced ? Enums.PlacementStatus.PLACED : !left.isEmpty() ? Enums.PlacementStatus.INTERNSHIP : Enums.PlacementStatus.NOT_PLACED);
        students.save(s);
    }

    private void updateStudentStatus(Student s, Enums.JobType type) {
        if (type == Enums.JobType.FULL_TIME || type == Enums.JobType.APPRENTICESHIP) {
            s.setPlacementStatus(Enums.PlacementStatus.PLACED);
        } else if (s.getPlacementStatus() != Enums.PlacementStatus.PLACED) {
            s.setPlacementStatus(Enums.PlacementStatus.INTERNSHIP);
        }
        students.save(s);
    }

    public record ImportResult(int rows, int created, int skipped, List<String> errors) {}

    /**
     * Result upload. Expected columns (header names are flexible):
     * Student ID/PRN, Name, Department, Company, Role, Package (LPA), Location, Status [, Type, Joining Date, College, Stipend].
     * Rows with Status other than Selected/Placed/Joined only update the matching application status.
     */
    @Transactional
    public ImportResult importResults(MultipartFile file) {
        List<Map<String, String>> rows;
        try {
            rows = Csv.readWithHeader(file.getInputStream());
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Could not read CSV");
        }
        int created = 0, skipped = 0;
        List<String> errors = new ArrayList<>();
        int line = 1;
        for (Map<String, String> r : rows) {
            line++;
            try {
                String prn = first(r, "studentid", "prn", "erpid", "rollno");
                String name = first(r, "name", "studentname");
                String companyName = first(r, "company", "companyname");
                String role = first(r, "role", "jobrole", "designation");
                String status = Optional.ofNullable(first(r, "status")).orElse("Selected").trim().toUpperCase(Locale.ROOT).replace(' ', '_');
                if ((prn == null && name == null) || companyName == null) {
                    errors.add("Row " + line + ": Student ID/Name and Company are required");
                    skipped++;
                    continue;
                }
                Student s = prn == null ? null : students.findByPrnIgnoreCase(prn).orElse(null);
                Company c = companies.findByNameIgnoreCase(companyName).orElseGet(() -> {
                    Company nc = new Company();
                    nc.setName(companyName);
                    return companies.save(nc);
                });
                Opportunity opp = opportunities.findByCompanyIdOrderByCreatedAtDesc(c.getId()).stream()
                        .filter(o -> role == null || role.equalsIgnoreCase(o.getRole())).findFirst().orElse(null);

                Application app = (s != null && opp != null)
                        ? applications.findByStudentIdAndOpportunityId(s.getId(), opp.getId()).orElse(null) : null;
                boolean isPlaced = status.equals("SELECTED") || status.equals("PLACED") || status.equals("JOINED");
                if (app != null) {
                    Enums.ApplicationStatus as = isPlaced
                            ? (status.equals("JOINED") ? Enums.ApplicationStatus.JOINED : Enums.ApplicationStatus.SELECTED)
                            : parseAppStatus(status);
                    if (as != null && as != app.getStatus()) {
                        app.setStatus(as);
                        app.setUpdatedAt(LocalDateTime.now());
                        applications.save(app);
                    }
                }
                if (!isPlaced) { skipped++; continue; }

                String resolvedRole = role != null ? role : (opp != null ? opp.getRole() : "-");
                String keyPrn = s != null ? s.getPrn() : (prn != null ? prn : name);
                if (placements.existsByPrnIgnoreCaseAndCompanyNameIgnoreCaseAndRoleIgnoreCase(keyPrn, c.getName(), resolvedRole)) {
                    skipped++;
                    continue;
                }
                Placement p = new Placement();
                p.setStudent(s);
                p.setPrn(keyPrn);
                p.setStudentName(s != null ? s.getName() : name);
                p.setDepartment(Optional.ofNullable(first(r, "department", "branch")).orElse(s != null ? s.getDepartment() : null));
                p.setCollege(Optional.ofNullable(first(r, "college")).orElse(s != null ? s.getCollege() : null));
                p.setPassoutYear(s != null ? s.getPassoutYear() : parseInt(first(r, "passoutyear", "batch")));
                p.setCompany(c);
                p.setCompanyName(c.getName());
                p.setOpportunityId(opp != null ? opp.getId() : null);
                p.setRole(resolvedRole);
                String type = first(r, "type", "jobtype");
                Enums.JobType jt = type != null && type.toLowerCase(Locale.ROOT).contains("intern")
                        ? Enums.JobType.INTERNSHIP : (opp != null ? opp.getJobType() : Enums.JobType.FULL_TIME);
                p.setJobType(jt);
                p.setPackageLpa(parseDouble(first(r, "package", "packagelpa", "ctc", "packageinlpa")));
                if (p.getPackageLpa() == null && opp != null) p.setPackageLpa(opp.getPackageLpa());
                Double stipend = parseDouble(first(r, "stipend", "stipendpermonth"));
                Integer stipendValue = stipend != null ? Integer.valueOf(stipend.intValue()) : (opp != null ? opp.getStipendPerMonth() : null);
                p.setStipendPerMonth(stipendValue);
                p.setLocation(Optional.ofNullable(first(r, "location", "joblocation")).orElse(opp != null ? opp.getLocation() : null));
                String jd = first(r, "joiningdate");
                if (jd != null) try { p.setJoiningDate(LocalDate.parse(jd).atStartOfDay()); } catch (Exception ignored) {}
                p.setPlacementYear(LocalDate.now().getYear());
                p.setAcademicYear(academicYear(LocalDate.now()));
                placements.save(p);
                if (s != null) {
                    updateStudentStatus(s, jt);
                    notifications.notify(s, Enums.NotificationType.SELECTED,
                            LocalizedText.of(Msg.of("selected.title", "company", c.getName()), Msg.of("selected.body", "role", p.getRole())),
                            "/placements");
                }
                created++;
            } catch (Exception e) {
                errors.add("Row " + line + ": " + e.getMessage());
                skipped++;
            }
        }
        audit.log("RESULTS_IMPORT", file.getOriginalFilename() + ": " + created + " placements created, " + skipped + " skipped");
        return new ImportResult(rows.size(), created, skipped, errors);
    }

    @Transactional
    public Placement save(Long id, Placement in) {
        Placement p = id == null ? new Placement() : placements.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (in.getStudentName() == null || in.getCompanyName() == null)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Student name and company are required");
        p.setStudentName(in.getStudentName());
        p.setPrn(in.getPrn());
        p.setDepartment(in.getDepartment());
        p.setCollege(in.getCollege());
        p.setCompanyName(in.getCompanyName());
        p.setCompany(companies.findByNameIgnoreCase(in.getCompanyName()).orElse(null));
        p.setRole(in.getRole());
        p.setJobType(in.getJobType() == null ? Enums.JobType.FULL_TIME : in.getJobType());
        p.setPackageLpa(in.getPackageLpa());
        p.setStipendPerMonth(in.getStipendPerMonth());
        p.setLocation(in.getLocation());
        p.setJoiningDate(in.getJoiningDate());
        p.setShowInGallery(in.isShowInGallery());
        p.setPlacementYear(in.getPlacementYear() == null ? LocalDate.now().getYear() : in.getPlacementYear());
        p.setAcademicYear(in.getAcademicYear() == null ? academicYear(LocalDate.now()) : in.getAcademicYear());
        if (in.getPrn() != null) students.findByPrnIgnoreCase(in.getPrn()).ifPresent(s -> {
            p.setStudent(s);
            p.setPassoutYear(s.getPassoutYear());
        });
        Placement saved = placements.save(p);
        if (saved.getStudent() != null) updateStudentStatus(saved.getStudent(), saved.getJobType());
        audit.log(id == null ? "PLACEMENT_CREATE" : "PLACEMENT_UPDATE", saved.getStudentName() + " @ " + saved.getCompanyName());
        return saved;
    }

    private static Enums.ApplicationStatus parseAppStatus(String s) {
        try { return Enums.ApplicationStatus.valueOf(s); } catch (Exception e) { return null; }
    }

    private static String first(Map<String, String> r, String... keys) {
        for (String k : keys) {
            String v = r.get(k);
            if (v != null && !v.isBlank()) return v.trim();
        }
        return null;
    }

    private static Double parseDouble(String s) {
        if (s == null) return null;
        String cleaned = s.replaceAll("[^0-9.]", "");
        if (cleaned.isEmpty()) return null;
        try { return Double.parseDouble(cleaned); } catch (NumberFormatException e) { return null; }
    }

    private static Integer parseInt(String s) {
        Double d = parseDouble(s);
        return d == null ? null : d.intValue();
    }
}
