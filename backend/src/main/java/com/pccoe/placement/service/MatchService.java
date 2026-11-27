package com.pccoe.placement.service;

import com.pccoe.placement.model.*;
import com.pccoe.placement.repo.ApplicationRepository;
import com.pccoe.placement.repo.OpportunityRepository;
import com.pccoe.placement.repo.StudentProfileRepository;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.*;
import java.util.regex.Pattern;

/**
 * Resume-to-job match without AI: finds known skills in the job text and in the student's resume profile
 * (skills, projects, internships, certifications) and compares them. Explainable: shows matched and missing skills.
 * Runs entirely on the server; no student data leaves the college system.
 */
@Service
public class MatchService {
    /** canonical skill -> extra spellings */
    static final Map<String, List<String>> SKILLS = new LinkedHashMap<>();
    static {
        String[][] d = {
                {"Java"}, {"Spring Boot", "springboot", "spring framework", "spring mvc"}, {"Python"}, {"C++", "cpp"}, {"C#", "c sharp", ".net", "dotnet"}, {"JavaScript", "js", "es6"},
                {"TypeScript"}, {"React", "react.js", "reactjs"}, {"Angular"}, {"Node.js", "nodejs", "express.js"}, {"HTML"}, {"CSS", "tailwind"},
                {"SQL", "mysql", "postgresql", "postgres", "oracle db", "joins"}, {"MongoDB", "nosql"}, {"Data Structures", "dsa", "algorithms"},
                {"OOP", "object oriented", "object-oriented"}, {"Git", "github"}, {"Linux", "unix", "shell scripting", "bash"}, {"Docker", "containers"},
                {"Kubernetes", "k8s"}, {"AWS", "amazon web services"}, {"Azure"}, {"GCP", "google cloud"}, {"DevOps", "ci/cd", "jenkins"},
                {"REST APIs", "rest api", "restful", "microservices"}, {"Machine Learning", "ml", "scikit-learn"}, {"Deep Learning", "tensorflow", "pytorch", "neural network"},
                {"Data Analysis", "data analytics", "pandas", "numpy"}, {"Excel", "ms excel", "advanced excel"}, {"Power BI", "powerbi"}, {"Tableau"},
                {"Statistics"}, {"Android", "kotlin"}, {"Flutter"}, {"Testing", "selenium", "junit", "manual testing", "qa"},
                {"AutoCAD"}, {"SolidWorks"}, {"CATIA"}, {"ANSYS", "fea", "finite element"}, {"Creo"}, {"GD&T", "gd and t"}, {"CNC", "cnc programming"},
                {"Manufacturing", "production planning", "lean manufacturing", "six sigma"}, {"Thermodynamics"}, {"HVAC"}, {"MATLAB", "simulink"},
                {"PLC", "plc programming"}, {"SCADA"}, {"Embedded C", "embedded systems", "microcontroller"}, {"Arduino"}, {"Raspberry Pi"}, {"IoT", "internet of things"},
                {"Verilog", "systemverilog", "vhdl"}, {"VLSI", "asic", "fpga", "static timing"}, {"Digital Electronics", "cmos"}, {"Signal Processing", "dsp"},
                {"Networking", "ccna", "tcp/ip", "routing"}, {"Power Systems"}, {"Electrical Design", "switchgear", "eplan"},
                {"STAAD Pro", "staad"}, {"Revit"}, {"Surveying"}, {"Estimation", "quantity surveying", "billing"}, {"Construction Management", "site execution"},
                {"Communication", "communication skills", "verbal", "presentation"}, {"Aptitude", "quantitative", "logical reasoning"}, {"Teamwork", "team player"},
                {"Leadership"}, {"Problem Solving"}, {"Business Analysis", "requirement gathering", "brd"}, {"Agile", "scrum", "jira"}};
        for (String[] row : d) SKILLS.put(row[0], Arrays.asList(row).subList(1, row.length));
    }
    private static final Map<String, Pattern> PATTERNS = new LinkedHashMap<>();
    static {
        SKILLS.forEach((canon, alts) -> {
            List<String> all = new ArrayList<>(alts);
            all.add(canon);
            String alt = String.join("|", all.stream().map(a -> Pattern.quote(a.toLowerCase(Locale.ROOT))).toList());
            PATTERNS.put(canon, Pattern.compile("(?<![a-z0-9+#])(" + alt + ")(?![a-z0-9+#])"));
        });
    }

    private final StudentProfileRepository profiles;
    private final OpportunityRepository opportunities;
    private final ApplicationRepository applications;
    private final OpportunityService opportunityService;
    private final EligibilityService eligibility;

    public MatchService(StudentProfileRepository profiles, OpportunityRepository opportunities, ApplicationRepository applications,
                        OpportunityService opportunityService, EligibilityService eligibility) {
        this.profiles = profiles;
        this.opportunities = opportunities;
        this.applications = applications;
        this.opportunityService = opportunityService;
        this.eligibility = eligibility;
    }

    static Set<String> extract(String text) {
        Set<String> out = new LinkedHashSet<>();
        if (text == null || text.isBlank()) return out;
        String t = text.toLowerCase(Locale.ROOT);
        PATTERNS.forEach((canon, p) -> { if (p.matcher(t).find()) out.add(canon); });
        return out;
    }

    static Set<String> jobSkills(Opportunity o) {
        return extract(String.join("\n", Objects.toString(o.getRole(), ""), Objects.toString(o.getDescription(), ""),
                Objects.toString(o.getOtherRequirements(), ""), Objects.toString(o.getInstructions(), "")));
    }

    static Set<String> studentSkills(StudentProfile p) {
        Set<String> out = new LinkedHashSet<>();
        if (p == null) return out;
        StringBuilder sb = new StringBuilder();
        p.getSkills().forEach(s -> sb.append(s).append('\n'));
        p.getProjects().forEach(m -> sb.append(m.getOrDefault("tech", "")).append(' ').append(m.getOrDefault("description", "")).append(' ').append(m.getOrDefault("title", "")).append('\n'));
        p.getInternships().forEach(m -> sb.append(m.getOrDefault("role", "")).append(' ').append(m.getOrDefault("description", "")).append('\n'));
        p.getCertifications().forEach(m -> sb.append(m.getOrDefault("name", "")).append('\n'));
        sb.append(Objects.toString(p.getHeadline(), "")).append('\n').append(Objects.toString(p.getSummary(), ""));
        out.addAll(extract(sb.toString()));
        return out;
    }

    public record Match(Integer percent, boolean eligible, List<String> matched, List<String> missing, boolean hasProfile, String advice) {}

    public Match match(Student s, Opportunity o) {
        StudentProfile p = profiles.findByStudentId(s.getId()).orElse(null);
        boolean eligible = eligibility.isEligible(s, o);
        Set<String> need = jobSkills(o);
        Set<String> have = studentSkills(p);
        List<String> matched = need.stream().filter(have::contains).toList();
        List<String> missing = need.stream().filter(x -> !have.contains(x)).toList();
        Integer pct;
        String advice;
        if (need.isEmpty()) {
            pct = null;
            advice = eligible ? "The notice doesn't list specific skills. You meet the eligibility criteria." : "You don't meet the eligibility criteria for this drive.";
        } else {
            pct = (int) Math.round(100.0 * matched.size() / need.size());
            if (!eligible) pct = Math.min(pct, 20);
            advice = p == null || p.getSkills().isEmpty() ? "Add your skills and projects in Profile & resume to get an accurate match."
                    : missing.isEmpty() ? "Your profile covers every skill this role mentions." : "Brush up on " + String.join(", ", missing.subList(0, Math.min(3, missing.size()))) + " before the test.";
        }
        return new Match(pct, eligible, matched, missing, p != null, advice);
    }

    /** Open drives the student is eligible for and hasn't registered for, best match first. */
    public List<Map<String, Object>> suggestions(Student s, int limit) {
        Set<Long> applied = new HashSet<>();
        applications.findByStudentIdOrderByAppliedAtDesc(s.getId()).forEach(a -> applied.add(a.getOpportunity().getId()));
        List<Map<String, Object>> out = new ArrayList<>();
        for (Opportunity o : opportunities.findAll()) {
            if (applied.contains(o.getId()) || !opportunityService.registrationOpen(o)) continue;
            Match m = match(s, o);
            if (!m.eligible()) continue;
            Map<String, Object> r = new LinkedHashMap<>();
            r.put("opportunity", o);
            r.put("match", m);
            out.add(r);
        }
        out.sort(Comparator.comparing((Map<String, Object> r) -> { Integer p = ((Match) r.get("match")).percent(); return p == null ? 0 : -p; })
                .thenComparing(r -> Optional.ofNullable(((Opportunity) r.get("opportunity")).getRegistrationDeadline()).orElse(LocalDateTime.MAX)));
        return out.size() > limit ? out.subList(0, limit) : out;
    }
}
