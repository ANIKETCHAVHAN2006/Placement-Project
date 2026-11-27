package com.pccoe.placement.service;

import com.pccoe.placement.model.*;
import com.pccoe.placement.repo.*;
import com.pccoe.placement.util.Lists;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.*;
import java.util.function.Predicate;
import java.util.stream.Collectors;

@Service
public class AnalyticsService {
    private final StudentRepository students;
    private final PlacementRepository placements;
    private final ApplicationRepository applications;
    private final OpportunityRepository opportunities;
    private final CompanyRepository companies;

    public AnalyticsService(StudentRepository students, PlacementRepository placements,
                            ApplicationRepository applications, OpportunityRepository opportunities,
                            CompanyRepository companies) {
        this.students = students;
        this.placements = placements;
        this.applications = applications;
        this.opportunities = opportunities;
        this.companies = companies;
    }

    public record Filter(String academicYear, String department, String college, Integer passoutYear,
                         String company, String jobType) {
        boolean dept(String d) { return blank(department) || eq(department, d); }
        boolean coll(String c) { return blank(college) || eq(college, c); }
        boolean year(Integer y) { return passoutYear == null || passoutYear.equals(y); }
        boolean comp(String c) { return blank(company) || eq(company, c); }
        boolean type(Enums.JobType t) {
            if (blank(jobType)) return true;
            if (jobType.equalsIgnoreCase("INTERNSHIP")) return t == Enums.JobType.INTERNSHIP || t == Enums.JobType.INTERNSHIP_PPO;
            return t != null && t.name().equalsIgnoreCase(jobType);
        }
        boolean ay(String a) { return blank(academicYear) || eq(academicYear, a); }
        private static boolean blank(String s) { return s == null || s.isBlank(); }
        private static boolean eq(String a, String b) { return b != null && a.trim().equalsIgnoreCase(b.trim()); }
    }

    public Map<String, Object> overview(Filter f) {
        List<Student> cohort = students.findAll().stream()
                .filter(s -> f.dept(s.getDepartment()) && f.coll(s.getCollege()) && f.year(s.getPassoutYear())).toList();
        Set<Long> cohortIds = cohort.stream().map(Student::getId).collect(Collectors.toSet());

        List<Placement> pl = placements.findAll().stream()
                .filter(p -> f.dept(p.getDepartment()) && f.coll(p.getCollege()) && f.year(p.getPassoutYear())
                        && f.comp(p.getCompanyName()) && f.type(p.getJobType()) && f.ay(p.getAcademicYear()))
                .toList();
        List<Placement> fullTime = pl.stream().filter(p -> p.getJobType() == Enums.JobType.FULL_TIME
                || p.getJobType() == Enums.JobType.APPRENTICESHIP).toList();

        List<Opportunity> opps = opportunities.findAll().stream()
                .filter(o -> o.getStatus() != Enums.OpportunityStatus.DRAFT && o.getStatus() != Enums.OpportunityStatus.SCHEDULED)
                .filter(o -> f.comp(o.getCompany().getName()) && f.type(o.getJobType()) && f.ay(o.getAcademicYear()))
                .filter(o -> f.department() == null || f.department().isBlank() || Lists.allows(o.getEligibleDepartments(), f.department()))
                .toList();
        Set<Long> oppIds = opps.stream().map(Opportunity::getId).collect(Collectors.toSet());

        List<Application> apps = applications.findAll().stream()
                .filter(a -> cohortIds.contains(a.getStudent().getId()) && oppIds.contains(a.getOpportunity().getId()))
                .toList();

        Map<String, Object> m = new LinkedHashMap<>();
        // Placement % is measured against the student cohort in the system (current batches);
        // historical offers still count towards offers, packages and trends.
        Set<String> cohortPrns = cohort.stream().map(s -> s.getPrn().toUpperCase(Locale.ROOT)).collect(Collectors.toSet());
        long placedStudents = fullTime.stream().map(Placement::getPrn).filter(Objects::nonNull)
                .map(p -> p.toUpperCase(Locale.ROOT)).filter(cohortPrns::contains).distinct().count();
        long eligibleCohort = cohort.stream().filter(s -> s.getPlacementStatus() != Enums.PlacementStatus.OPTED_OUT
                && s.getPlacementStatus() != Enums.PlacementStatus.HIGHER_STUDIES).count();
        m.put("totalStudents", cohort.size());
        m.put("eligibleStudents", eligibleCohort);
        m.put("registeredStudents", apps.stream().map(a -> a.getStudent().getId()).distinct().count());
        m.put("totalApplications", apps.size());
        m.put("placedStudents", placedStudents);
        m.put("placementPercentage", eligibleCohort == 0 ? 0 : round1(100.0 * Math.min(placedStudents, eligibleCohort) / eligibleCohort));
        m.put("placedAllTime", fullTime.stream().map(p -> p.getPrn() == null ? p.getStudentName() : p.getPrn()).distinct().count());
        m.put("totalOffers", pl.size());
        m.put("totalCompanies", companies.count());
        m.put("companiesVisited", opps.stream().map(o -> o.getCompany().getId()).distinct().count());
        m.put("totalOpportunities", opps.size());
        m.put("internshipOpportunities", opps.stream().filter(Opportunity::isInternship).count());
        m.put("internshipOffers", pl.stream().filter(p -> p.getJobType() == Enums.JobType.INTERNSHIP || p.getJobType() == Enums.JobType.INTERNSHIP_PPO).count());

        List<Double> pk = fullTime.stream().map(Placement::getPackageLpa).filter(Objects::nonNull).sorted().toList();
        m.put("highestPackage", pk.isEmpty() ? null : pk.get(pk.size() - 1));
        m.put("lowestPackage", pk.isEmpty() ? null : pk.get(0));
        m.put("averagePackage", pk.isEmpty() ? null : round2(pk.stream().mapToDouble(Double::doubleValue).average().orElse(0)));
        m.put("medianPackage", pk.isEmpty() ? null : round2(pk.size() % 2 == 1 ? pk.get(pk.size() / 2)
                : (pk.get(pk.size() / 2 - 1) + pk.get(pk.size() / 2)) / 2));

        // Company-wise (top 12)
        m.put("companyWise", countBy(pl, Placement::getCompanyName).entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed()).limit(12)
                .map(e -> Map.of("name", e.getKey(), "count", e.getValue())).toList());

        // Department-wise
        Map<String, Long> deptTotals = cohort.stream().filter(s -> s.getDepartment() != null)
                .collect(Collectors.groupingBy(Student::getDepartment, TreeMap::new, Collectors.counting()));
        Map<String, Long> deptPlaced = fullTime.stream().filter(p -> p.getDepartment() != null && p.getPrn() != null
                        && cohortPrns.contains(p.getPrn().toUpperCase(Locale.ROOT)))
                .collect(Collectors.groupingBy(Placement::getDepartment, Collectors.mapping(
                        p -> p.getPrn() == null ? p.getStudentName() : p.getPrn(), Collectors.collectingAndThen(Collectors.toSet(), s -> (long) s.size()))));
        Set<String> depts = new TreeSet<>(deptTotals.keySet());
        depts.addAll(deptPlaced.keySet());
        List<Map<String, Object>> deptWise = new ArrayList<>();
        for (String d : depts) {
            long total = deptTotals.getOrDefault(d, 0L), placed = deptPlaced.getOrDefault(d, 0L);
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("department", d);
            row.put("total", total);
            row.put("placed", placed);
            row.put("percentage", total == 0 ? 0 : round1(100.0 * Math.min(placed, total) / total));
            deptWise.add(row);
        }
        m.put("departmentWise", deptWise);

        // Year-wise trend (all years, ignoring academicYear filter so the trend is meaningful)
        Map<Integer, List<Placement>> byYear = placements.findAll().stream()
                .filter(p -> p.getPlacementYear() != null)
                .filter(p -> f.dept(p.getDepartment()) && f.coll(p.getCollege()) && f.comp(p.getCompanyName()) && f.type(p.getJobType()))
                .collect(Collectors.groupingBy(Placement::getPlacementYear, TreeMap::new, Collectors.toList()));
        m.put("yearTrend", byYear.entrySet().stream().map(e -> {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("year", e.getKey());
            row.put("offers", e.getValue().size());
            row.put("averagePackage", round2(e.getValue().stream().map(Placement::getPackageLpa).filter(Objects::nonNull)
                    .mapToDouble(Double::doubleValue).average().orElse(0)));
            return row;
        }).toList());

        // Package distribution
        String[] labels = {"< ₹3 LPA", "₹3–5 LPA", "₹5–8 LPA", "₹8–12 LPA", "₹12+ LPA"};
        long[] buckets = new long[5];
        for (double p : pk) buckets[p < 3 ? 0 : p < 5 ? 1 : p < 8 ? 2 : p < 12 ? 3 : 4]++;
        List<Map<String, Object>> dist = new ArrayList<>();
        for (int i = 0; i < 5; i++) dist.add(Map.of("range", labels[i], "count", buckets[i]));
        m.put("packageDistribution", dist);

        // Internship vs full time (offers)
        m.put("offerTypes", countBy(pl, p -> label(p.getJobType())).entrySet().stream()
                .map(e -> Map.of("type", e.getKey(), "count", e.getValue())).toList());

        // Funnel
        m.put("funnel", List.of(
                stage("Registered", apps, a -> true),
                stage("Shortlisted", apps, a -> a.getStatus() != Enums.ApplicationStatus.REGISTERED
                        && !(a.getStatus() == Enums.ApplicationStatus.REJECTED && a.getAppeared() == null)),
                stage("Test", apps, a -> Boolean.TRUE.equals(a.getAppeared()) || in(a, Enums.ApplicationStatus.TEST,
                        Enums.ApplicationStatus.TECHNICAL_INTERVIEW, Enums.ApplicationStatus.HR_INTERVIEW,
                        Enums.ApplicationStatus.SELECTED, Enums.ApplicationStatus.JOINED, Enums.ApplicationStatus.WAITLISTED)),
                stage("Interview", apps, a -> in(a, Enums.ApplicationStatus.TECHNICAL_INTERVIEW, Enums.ApplicationStatus.HR_INTERVIEW,
                        Enums.ApplicationStatus.SELECTED, Enums.ApplicationStatus.JOINED, Enums.ApplicationStatus.WAITLISTED)),
                stage("Selected", apps, a -> in(a, Enums.ApplicationStatus.SELECTED, Enums.ApplicationStatus.JOINED)),
                stage("Joined", apps, a -> in(a, Enums.ApplicationStatus.JOINED))));

        // Internship conversion: interns -> PPO internships -> students who also got a full-time offer
        Set<String> interns = pl.stream().filter(p -> p.getJobType() == Enums.JobType.INTERNSHIP || p.getJobType() == Enums.JobType.INTERNSHIP_PPO)
                .map(Placement::getPrn).filter(Objects::nonNull).collect(Collectors.toSet());
        Set<String> ppo = pl.stream().filter(p -> p.getJobType() == Enums.JobType.INTERNSHIP_PPO)
                .map(Placement::getPrn).filter(Objects::nonNull).collect(Collectors.toSet());
        Set<String> ft = fullTime.stream().map(Placement::getPrn).filter(Objects::nonNull).collect(Collectors.toSet());
        m.put("internshipConversion", List.of(
                Map.of("stage", "Internship offers", "count", interns.size()),
                Map.of("stage", "With PPO track", "count", ppo.size()),
                Map.of("stage", "Converted to full-time", "count", interns.stream().filter(ft::contains).count())));

        m.put("filtersApplied", f);
        m.put("generatedAt", LocalDateTime.now());
        return m;
    }

    /** Department dashboard: overview restricted to one department + recruiting companies. */
    public Map<String, Object> department(String department, Filter base) {
        Filter f = new Filter(base.academicYear(), department, base.college(), base.passoutYear(), base.company(), base.jobType());
        Map<String, Object> m = new LinkedHashMap<>(overview(f));
        Map<String, Map<String, Object>> recruiting = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (Opportunity o : opportunities.findAll()) {
            if (o.getStatus() == Enums.OpportunityStatus.DRAFT || o.getStatus() == Enums.OpportunityStatus.SCHEDULED) continue;
            if (Lists.split(o.getEligibleDepartments()).isEmpty() || Lists.allows(o.getEligibleDepartments(), department)) {
                Map<String, Object> row = recruiting.computeIfAbsent(o.getCompany().getName(), k -> {
                    Map<String, Object> r = new LinkedHashMap<>();
                    r.put("company", o.getCompany());
                    r.put("roles", new TreeSet<String>());
                    r.put("selected", 0L);
                    return r;
                });
                @SuppressWarnings("unchecked") Set<String> roles = (Set<String>) row.get("roles");
                roles.add(o.getRole());
            }
        }
        for (Placement p : placements.findAll()) {
            if (p.getDepartment() == null || !p.getDepartment().equalsIgnoreCase(department)) continue;
            Map<String, Object> row = recruiting.get(p.getCompanyName());
            if (row != null) row.put("selected", (Long) row.get("selected") + 1);
        }
        m.put("department", department);
        m.put("recruitingCompanies", recruiting.values());
        return m;
    }

    private static Map<String, Object> stage(String name, List<Application> apps, Predicate<Application> p) {
        return Map.of("stage", name, "count", apps.stream().filter(p).count());
    }

    private static boolean in(Application a, Enums.ApplicationStatus... s) {
        return Arrays.asList(s).contains(a.getStatus());
    }

    private static String label(Enums.JobType t) {
        if (t == null) return "Full-Time";
        return switch (t) {
            case FULL_TIME -> "Full-Time";
            case INTERNSHIP -> "Internship";
            case INTERNSHIP_PPO -> "Internship + PPO";
            case APPRENTICESHIP -> "Apprenticeship";
        };
    }

    private static <T> Map<String, Long> countBy(List<T> items, java.util.function.Function<T, String> key) {
        return items.stream().map(key).filter(Objects::nonNull)
                .collect(Collectors.groupingBy(k -> k, LinkedHashMap::new, Collectors.counting()));
    }

    private static double round1(double v) { return Math.round(v * 10) / 10.0; }
    private static double round2(double v) { return Math.round(v * 100) / 100.0; }
}
