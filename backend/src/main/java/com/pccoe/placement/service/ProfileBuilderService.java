package com.pccoe.placement.service;

import com.pccoe.placement.model.*;
import com.pccoe.placement.repo.DocumentRepository;
import com.pccoe.placement.repo.StudentProfileRepository;
import com.pccoe.placement.repo.StudentRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

/** Student resume profile: editing with limits, completeness score, and placement-cell verification that locks sections. */
@Service
public class ProfileBuilderService {
    static final Map<String, List<String>> ITEM_KEYS = Map.of(
            "projects", List.of("title", "tech", "period", "link", "description"),
            "internships", List.of("company", "role", "period", "description"),
            "certifications", List.of("name", "issuer", "year", "link"));
    static final Map<String, Integer> MAX_ITEMS = Map.of("projects", 8, "internships", 6, "certifications", 15);
    static final List<String> LINK_KEYS = List.of("github", "linkedin", "portfolio", "coding");
    static final List<String> SCHOOL_KEYS = List.of("tenthPercent", "tenthBoard", "tenthYear", "twelfthPercent", "twelfthBoard", "twelfthYear", "diplomaPercent", "diplomaYear");

    private final StudentProfileRepository profiles;
    private final StudentRepository students;
    private final DocumentRepository documents;
    private final AuditService audit;

    public ProfileBuilderService(StudentProfileRepository profiles, StudentRepository students, DocumentRepository documents, AuditService audit) {
        this.profiles = profiles;
        this.students = students;
        this.documents = documents;
        this.audit = audit;
    }

    public StudentProfile of(Student s) {
        return profiles.findByStudentId(s.getId()).orElseGet(() -> {
            StudentProfile p = new StudentProfile();
            p.setStudentId(s.getId());
            return p;
        });
    }

    public Map<String, Object> view(Student s) {
        StudentProfile p = of(s);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("student", s);
        m.put("profile", p);
        m.put("completeness", completeness(s, p));
        m.put("lockable", StudentProfile.LOCKABLE);
        return m;
    }

    /** Saves what the student typed. Locked (verified) sections keep their stored values. */
    @Transactional
    public Map<String, Object> save(Student s, StudentProfile in) {
        StudentProfile p = of(s);
        Set<String> locked = p.getVerified().keySet();
        p.setHeadline(text(in.getHeadline(), 200));
        p.setSummary(text(in.getSummary(), 1500));
        p.setSkills(strings(in.getSkills(), 40, 60, "skills"));
        p.setLinks(links(in.getLinks()));
        if (!locked.contains("projects")) p.setProjects(items("projects", in.getProjects()));
        else if (!same(p.getProjects(), in.getProjects())) throw locked("projects");
        if (!locked.contains("internships")) p.setInternships(items("internships", in.getInternships()));
        else if (!same(p.getInternships(), in.getInternships())) throw locked("internships");
        if (!locked.contains("certifications")) p.setCertifications(items("certifications", in.getCertifications()));
        else if (!same(p.getCertifications(), in.getCertifications())) throw locked("certifications");
        if (!locked.contains("achievements")) p.setAchievements(strings(in.getAchievements(), 15, 300, "achievements"));
        else if (!Objects.equals(p.getAchievements(), in.getAchievements())) throw locked("achievements");
        if (!locked.contains("schooling")) p.setSchooling(schooling(in.getSchooling()));
        else if (!Objects.equals(clean(p.getSchooling()), clean(in.getSchooling()))) throw locked("schooling");
        p.setUpdatedAt(LocalDateTime.now());
        profiles.save(p);
        return view(s);
    }

    /** Placement cell marks a section verified (locks it) or reopens it for editing. */
    @Transactional
    public Map<String, Object> verify(Long studentId, String section, boolean verified, String by) {
        if (section == null || !StudentProfile.LOCKABLE.contains(section)) throw bad("Unknown section");
        Student s = students.findById(studentId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        StudentProfile p = of(s);
        Map<String, String> v = new LinkedHashMap<>(p.getVerified());
        if (verified) v.put(section, "Verified by " + by + " on " + LocalDate.now());
        else v.remove(section);
        p.setVerified(v);
        profiles.save(p);
        audit.logAs(by, verified ? "PROFILE_VERIFIED" : "PROFILE_UNLOCKED", s.getPrn() + " " + section);
        return view(s);
    }

    public record Completeness(int score, List<String> missing) {}

    public Completeness completeness(Student s, StudentProfile p) {
        int score = 0;
        List<String> missing = new ArrayList<>();
        if (!blank(p.getHeadline()) && !blank(p.getSummary())) score += 10; else missing.add("Add a headline and a short summary about yourself");
        if (p.getSkills().size() >= 5) score += 15; else missing.add("List at least 5 skills (" + p.getSkills().size() + " so far)");
        if (p.getProjects().size() >= 2) score += 20;
        else if (p.getProjects().size() == 1) { score += 10; missing.add("Add a second project"); }
        else missing.add("Add your projects");
        if (!p.getInternships().isEmpty()) score += 15; else missing.add("Add internships or training, if any");
        if (!p.getCertifications().isEmpty()) score += 10; else missing.add("Add certifications or courses");
        if (!blank(p.getLinks().get("linkedin")) || !blank(p.getLinks().get("github"))) score += 10; else missing.add("Add your LinkedIn or GitHub link");
        Map<String, String> sc = p.getSchooling();
        if (!blank(sc.get("tenthPercent")) && (!blank(sc.get("twelfthPercent")) || !blank(sc.get("diplomaPercent")))) score += 10;
        else missing.add("Add your 10th and 12th (or diploma) marks");
        if (!p.getAchievements().isEmpty()) score += 5; else missing.add("Add achievements, e.g. hackathons or positions of responsibility");
        if (!documents.findByStudentIdAndCategory(s.getId(), Enums.DocumentCategory.RESUME).isEmpty()) score += 5; else missing.add("Save a resume to My Documents");
        return new Completeness(Math.min(100, score), missing);
    }

    // ------------------------------------------------------------------ cleaning

    private static List<Map<String, String>> items(String kind, List<Map<String, String>> in) {
        List<Map<String, String>> out = new ArrayList<>();
        if (in == null) return out;
        if (in.size() > MAX_ITEMS.get(kind)) throw bad("At most " + MAX_ITEMS.get(kind) + " " + kind);
        for (Map<String, String> item : in) {
            if (item == null) continue;
            Map<String, String> m = new LinkedHashMap<>();
            for (String k : ITEM_KEYS.get(kind)) {
                String v = text(item.get(k), k.equals("description") ? 800 : 200);
                if (v == null) continue;
                if (k.equals("link") && !v.matches("(?i)https://\\S+")) throw bad("Links must start with https:// (" + v + ")");
                m.put(k, v);
            }
            String first = ITEM_KEYS.get(kind).get(0);
            if (m.isEmpty()) continue;
            if (!m.containsKey(first)) throw bad("Each of your " + kind + " needs a " + first);
            out.add(m);
        }
        return out;
    }

    private static List<String> strings(List<String> in, int max, int len, String what) {
        List<String> out = new ArrayList<>();
        if (in == null) return out;
        for (String s : in) {
            String v = text(s, len);
            if (v != null && !out.contains(v)) out.add(v);
        }
        if (out.size() > max) throw bad("At most " + max + " " + what);
        return out;
    }

    private static Map<String, String> links(Map<String, String> in) {
        Map<String, String> out = new LinkedHashMap<>();
        if (in == null) return out;
        for (String k : LINK_KEYS) {
            String v = text(in.get(k), 200);
            if (v == null) continue;
            if (!v.matches("(?i)https://\\S+")) throw bad("Profile links must start with https://");
            out.put(k, v);
        }
        return out;
    }

    private static Map<String, String> schooling(Map<String, String> in) {
        Map<String, String> out = clean(in);
        for (String k : List.of("tenthPercent", "twelfthPercent", "diplomaPercent")) {
            String v = out.get(k);
            if (v == null) continue;
            try {
                double d = Double.parseDouble(v);
                if (d < 0 || d > 100) throw bad("Percentages must be between 0 and 100");
            } catch (NumberFormatException e) { throw bad("Enter marks as a percentage, e.g. 87.4"); }
        }
        return out;
    }

    private static Map<String, String> clean(Map<String, String> in) {
        Map<String, String> out = new LinkedHashMap<>();
        if (in == null) return out;
        for (String k : SCHOOL_KEYS) { String v = text(in.get(k), 80); if (v != null) out.put(k, v); }
        return out;
    }

    private static boolean same(List<Map<String, String>> a, List<Map<String, String>> b) {
        return Objects.equals(a == null ? List.of() : a, b == null ? List.of() : b);
    }

    private static String text(String s, int max) {
        if (s == null || s.isBlank()) return null;
        String t = s.trim();
        return t.length() > max ? t.substring(0, max) : t;
    }

    private static boolean blank(String s) { return s == null || s.isBlank(); }
    private static ResponseStatusException bad(String m) { return new ResponseStatusException(HttpStatus.BAD_REQUEST, m); }
    private static ResponseStatusException locked(String section) {
        return new ResponseStatusException(HttpStatus.CONFLICT, "Your " + section + " were verified by the placement cell and are locked. Ask them to reopen the section to change it.");
    }
}
