package com.pccoe.placement.web;

import com.pccoe.placement.model.*;
import com.pccoe.placement.repo.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.*;
import java.util.stream.Collectors;

/** Company database, readable by every logged-in user. Writes live in AdminController. */
@RestController
@RequestMapping("/api/companies")
public class CompanyController {
    private final CompanyRepository companies;
    private final OpportunityRepository opportunities;
    private final PlacementRepository placements;

    public CompanyController(CompanyRepository companies, OpportunityRepository opportunities, PlacementRepository placements) {
        this.companies = companies;
        this.opportunities = opportunities;
        this.placements = placements;
    }

    @GetMapping
    public List<Map<String, Object>> list() {
        Map<Long, List<Placement>> byCompany = placements.findAll().stream().filter(p -> p.getCompany() != null)
                .collect(Collectors.groupingBy(p -> p.getCompany().getId()));
        Map<Long, List<Opportunity>> oppsBy = opportunities.findAll().stream()
                .filter(o -> o.getStatus() != Enums.OpportunityStatus.DRAFT && o.getStatus() != Enums.OpportunityStatus.SCHEDULED)
                .collect(Collectors.groupingBy(o -> o.getCompany().getId()));
        List<Map<String, Object>> out = new ArrayList<>();
        for (Company c : companies.findAll(org.springframework.data.domain.Sort.by("name"))) {
            List<Placement> pl = byCompany.getOrDefault(c.getId(), List.of());
            List<Opportunity> op = oppsBy.getOrDefault(c.getId(), List.of());
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("company", c);
            m.put("studentsSelected", pl.size());
            m.put("opportunities", op.size());
            m.put("highestPackage", pl.stream().map(Placement::getPackageLpa).filter(Objects::nonNull).max(Double::compare).orElse(null));
            m.put("roles", op.stream().map(Opportunity::getRole).distinct().limit(5).toList());
            m.put("yearsVisited", yearsVisited(op, pl));
            out.add(m);
        }
        return out;
    }

    @GetMapping("/{id}")
    public Map<String, Object> detail(@PathVariable Long id) {
        Company c = companies.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        List<Opportunity> op = opportunities.findByCompanyIdOrderByCreatedAtDesc(id).stream()
                .filter(o -> o.getStatus() != Enums.OpportunityStatus.DRAFT && o.getStatus() != Enums.OpportunityStatus.SCHEDULED).toList();
        List<Placement> pl = placements.findByCompanyIdOrderByPlacementYearDesc(id);

        // History table: Year | Role | Department | Package | Students selected
        Map<String, Map<String, Object>> rows = new LinkedHashMap<>();
        for (Placement p : pl) {
            String key = p.getPlacementYear() + "|" + p.getRole() + "|" + p.getDepartment() + "|" + p.getPackageLpa() + "|" + p.getJobType();
            Map<String, Object> r = rows.computeIfAbsent(key, k -> {
                Map<String, Object> nr = new LinkedHashMap<>();
                nr.put("year", p.getPlacementYear());
                nr.put("role", p.getRole());
                nr.put("department", p.getDepartment());
                nr.put("packageLpa", p.getPackageLpa());
                nr.put("stipendPerMonth", p.getStipendPerMonth());
                nr.put("jobType", p.getJobType());
                nr.put("selected", 0);
                return nr;
            });
            r.put("selected", (Integer) r.get("selected") + 1);
        }
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("company", c);
        m.put("opportunities", op);
        m.put("history", rows.values());
        m.put("studentsSelected", pl.size());
        m.put("departmentsRecruited", pl.stream().map(Placement::getDepartment).filter(Objects::nonNull).distinct().sorted().toList());
        m.put("rolesOffered", op.stream().map(Opportunity::getRole).distinct().toList());
        m.put("internships", op.stream().filter(Opportunity::isInternship).count());
        m.put("yearsVisited", yearsVisited(op, pl));
        return m;
    }

    private static List<Integer> yearsVisited(List<Opportunity> op, List<Placement> pl) {
        TreeSet<Integer> years = new TreeSet<>(Comparator.reverseOrder());
        op.forEach(o -> { if (o.getNoticeDate() != null) years.add(o.getNoticeDate().getYear()); });
        pl.forEach(p -> { if (p.getPlacementYear() != null) years.add(p.getPlacementYear()); });
        return new ArrayList<>(years);
    }
}
