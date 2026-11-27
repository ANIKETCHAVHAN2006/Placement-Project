package com.pccoe.placement.service;

import com.pccoe.placement.model.*;
import com.pccoe.placement.repo.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

/**
 * Accreditation and ranking reports from placement data:
 * NIRF (graduation outcome per programme: students, placed, higher studies, median salary in rupees),
 * NAAC criterion 5.2.1 (students placed with employer and package) and 5.2.2 (progression to higher studies),
 * and a college-by-college comparison for the PCET group.
 */
@Service
public class ReportService {
    private final StudentRepository students;
    private final PlacementRepository placements;
    private final OpportunityRepository opportunities;

    public ReportService(StudentRepository students, PlacementRepository placements, OpportunityRepository opportunities) {
        this.students = students;
        this.placements = placements;
        this.opportunities = opportunities;
    }

    private static boolean inCollege(String value, String college) {
        return college == null || college.isBlank() || college.equalsIgnoreCase(Objects.toString(value, ""));
    }

    @Transactional(readOnly = true)
    public List<Integer> batches() {
        TreeSet<Integer> b = new TreeSet<>(Comparator.reverseOrder());
        students.findAll().stream().map(Student::getPassoutYear).filter(Objects::nonNull).forEach(b::add);
        placements.findAll().stream().map(Placement::getPassoutYear).filter(Objects::nonNull).forEach(b::add);
        return new ArrayList<>(b);
    }

    /** NIRF: one row per programme (branch) for a graduating batch. Salaries in rupees per annum, as NIRF asks. */
    @Transactional(readOnly = true)
    public Map<String, Object> nirf(int batch, String college) {
        List<Student> all = students.findAll().stream().filter(s -> Objects.equals(s.getPassoutYear(), batch) && inCollege(s.getCollege(), college)).toList();
        List<Placement> ps = placements.findAll().stream().filter(p -> Objects.equals(p.getPassoutYear(), batch) && inCollege(p.getCollege(), college)).toList();
        List<Map<String, Object>> rows = new ArrayList<>();
        TreeSet<String> depts = new TreeSet<>();
        all.forEach(s -> { if (s.getDepartment() != null) depts.add(s.getDepartment()); });
        ps.forEach(p -> { if (p.getDepartment() != null) depts.add(p.getDepartment()); });
        for (String d : depts) rows.add(nirfRow(batch, d, all.stream().filter(s -> d.equals(s.getDepartment())).toList(), ps.stream().filter(p -> d.equals(p.getDepartment())).toList()));
        Map<String, Object> total = nirfRow(batch, "Total", all, ps);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("batch", batch);
        out.put("academicYear", (batch - 1) + "-" + String.format("%02d", batch % 100));
        out.put("college", college);
        out.put("rows", rows);
        out.put("total", total);
        return out;
    }

    private static Map<String, Object> nirfRow(int batch, String programme, List<Student> pool, List<Placement> ps) {
        var st = PublicSiteService.stats(pool, ps, batch, null);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("programme", programme);
        m.put("graduating", pool.size());
        m.put("placed", st.placed());
        m.put("higherStudies", pool.stream().filter(s -> s.getPlacementStatus() == Enums.PlacementStatus.HIGHER_STUDIES).count());
        m.put("medianSalaryRupees", st.medianLpa() == null ? null : Math.round(st.medianLpa() * 100_000));
        m.put("highestLpa", st.highestLpa());
        m.put("placementPercent", st.placementPercent());
        return m;
    }

    /** NAAC 5.2.1 (placed students with employer and package) and 5.2.2 (higher studies). */
    @Transactional(readOnly = true)
    public Map<String, Object> naac(int batch, String college) {
        String year = (batch - 1) + "-" + String.format("%02d", batch % 100);
        Map<Long, Opportunity> opps = new HashMap<>();
        opportunities.findAll().forEach(o -> opps.put(o.getId(), o));
        List<Map<String, Object>> placed = new ArrayList<>();
        for (Placement p : placements.findAll()) {
            if (!Objects.equals(p.getPassoutYear(), batch) || !inCollege(p.getCollege(), college) || p.getJobType() == Enums.JobType.INTERNSHIP) continue;
            Opportunity o = p.getOpportunityId() == null ? null : opps.get(p.getOpportunityId());
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("year", year);
            m.put("studentName", p.getStudentName());
            m.put("prn", p.getPrn());
            m.put("programme", p.getDepartment());
            m.put("employer", p.getCompanyName());
            m.put("employerContact", o == null ? "" : String.join(", ", new ArrayList<>(List.of(Objects.toString(o.getContactPerson(), ""), Objects.toString(o.getContactEmail(), ""))).stream().filter(x -> !x.isBlank()).toList()));
            m.put("packageLpa", p.getPackageLpa());
            m.put("role", p.getRole());
            placed.add(m);
        }
        placed.sort(Comparator.comparing((Map<String, Object> m) -> Objects.toString(m.get("programme"), "")).thenComparing(m -> Objects.toString(m.get("studentName"), "")));
        List<Map<String, Object>> higher = new ArrayList<>();
        for (Student s : students.findAll()) {
            if (!Objects.equals(s.getPassoutYear(), batch) || !inCollege(s.getCollege(), college) || s.getPlacementStatus() != Enums.PlacementStatus.HIGHER_STUDIES) continue;
            higher.add(new LinkedHashMap<>(Map.of("year", year, "studentName", s.getName(), "prn", s.getPrn(), "programme", s.getDepartment(),
                    "institution", "", "programmeAdmitted", "")));
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("batch", batch);
        out.put("academicYear", year);
        out.put("placed", placed);
        out.put("distinctStudentsPlaced", placed.stream().map(m -> Objects.toString(m.get("prn"), Objects.toString(m.get("studentName"), ""))).distinct().count());
        out.put("higherStudies", higher);
        return out;
    }

    /** One row per college for the group-level view. */
    @Transactional(readOnly = true)
    public List<Map<String, Object>> colleges(int batch) {
        List<Student> all = students.findAll();
        List<Placement> ps = placements.findAll();
        TreeSet<String> names = new TreeSet<>();
        all.stream().map(Student::getCollege).filter(Objects::nonNull).forEach(names::add);
        List<Map<String, Object>> out = new ArrayList<>();
        for (String c : names) {
            var st = PublicSiteService.stats(all.stream().filter(s -> c.equals(s.getCollege())).toList(), ps.stream().filter(p -> c.equals(p.getCollege())).toList(), batch, null);
            if (st.students() == 0 && st.placed() == 0) continue;
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("college", c);
            m.put("stats", st);
            out.add(m);
        }
        return out;
    }
}
