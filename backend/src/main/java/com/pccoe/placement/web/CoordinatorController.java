package com.pccoe.placement.web;

import com.pccoe.placement.model.*;
import com.pccoe.placement.repo.ApplicationRepository;
import com.pccoe.placement.repo.OpportunityRepository;
import com.pccoe.placement.repo.StudentRepository;
import com.pccoe.placement.security.CurrentUser;
import com.pccoe.placement.service.ApplicationService;
import com.pccoe.placement.service.EligibilityService;
import com.pccoe.placement.service.OpportunityService;
import com.pccoe.placement.util.Lists;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.*;

/** Department coordinator views. Every query is limited to the coordinator's department. */
@RestController
@RequestMapping("/api/coordinator")
public class CoordinatorController {
    private final CurrentUser current;
    private final OpportunityRepository opportunities;
    private final ApplicationRepository applicationRepo;
    private final ApplicationService applications;
    private final StudentRepository students;
    private final EligibilityService eligibility;

    public CoordinatorController(CurrentUser current, OpportunityRepository opportunities, ApplicationRepository applicationRepo,
                                 ApplicationService applications, StudentRepository students, EligibilityService eligibility) {
        this.current = current;
        this.opportunities = opportunities;
        this.applicationRepo = applicationRepo;
        this.applications = applications;
        this.students = students;
        this.eligibility = eligibility;
    }

    private String dept(String requested) {
        User u = current.user();
        if (u.getRole() == Enums.Role.COORDINATOR) return u.getDepartment();
        if (requested == null || requested.isBlank()) throw new IllegalArgumentException("department is required");
        return requested;
    }

    @GetMapping("/opportunities")
    public List<Map<String, Object>> opportunities(@RequestParam(required = false) String department) {
        String d = dept(department);
        List<Student> deptStudents = students.findByDepartmentIgnoreCase(d);
        List<Map<String, Object>> out = new ArrayList<>();
        for (Opportunity o : opportunities.findByStatusInOrderByCreatedAtDesc(
                List.of(Enums.OpportunityStatus.PUBLISHED, Enums.OpportunityStatus.CLOSED))) {
            if (!Lists.split(o.getEligibleDepartments()).isEmpty() && !Lists.allows(o.getEligibleDepartments(), d)) continue;
            List<Application> apps = applicationRepo.findByOpportunityIdOrderByAppliedAtAsc(o.getId()).stream()
                    .filter(a -> d.equalsIgnoreCase(a.getStudent().getDepartment())).toList();
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("opportunity", o);
            m.put("displayStatus", OpportunityService.displayStatus(o));
            m.put("eligibleStudents", deptStudents.stream().filter(s -> eligibility.isEligible(s, o)).count());
            m.put("registered", apps.size());
            m.put("appeared", apps.stream().filter(a -> Boolean.TRUE.equals(a.getAppeared())).count());
            m.put("selected", apps.stream().filter(a -> a.getStatus() == Enums.ApplicationStatus.SELECTED
                    || a.getStatus() == Enums.ApplicationStatus.JOINED).count());
            out.add(m);
        }
        return out;
    }

    @GetMapping("/opportunities/{id}/students")
    public Map<String, Object> opportunityStudents(@PathVariable Long id, @RequestParam(required = false) String department) {
        String d = dept(department);
        Opportunity o = opportunities.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        Map<Long, Application> apps = new HashMap<>();
        applicationRepo.findByOpportunityIdOrderByAppliedAtAsc(id).forEach(a -> apps.put(a.getStudent().getId(), a));
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Student s : students.findByDepartmentIgnoreCase(d)) {
            EligibilityService.Result r = eligibility.evaluate(s, o);
            Application a = apps.get(s.getId());
            if (!r.eligible() && a == null) continue;
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("student", Map.of("id", s.getId(), "prn", s.getPrn(), "name", s.getName(),
                    "cgpa", s.getCgpa() == null ? "-" : s.getCgpa(), "passoutYear", s.getPassoutYear() == null ? "-" : s.getPassoutYear()));
            m.put("eligible", r.eligible());
            m.put("application", a == null ? null : applications.adminView(a));
            rows.add(m);
        }
        return Map.of("opportunity", o, "students", rows);
    }

    @GetMapping("/students")
    public List<Map<String, Object>> students(@RequestParam(required = false) String department) {
        String d = dept(department);
        Map<Long, List<Application>> byStudent = new HashMap<>();
        applicationRepo.findAll().forEach(a -> byStudent.computeIfAbsent(a.getStudent().getId(), k -> new ArrayList<>()).add(a));
        return students.findByDepartmentIgnoreCase(d).stream()
                .sorted(Comparator.comparing(Student::getName, Comparator.nullsLast(String::compareToIgnoreCase)))
                .map(s -> {
                    List<Application> apps = byStudent.getOrDefault(s.getId(), List.of());
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("student", s);
                    m.put("applications", apps.size());
                    m.put("selected", apps.stream().filter(a -> a.getStatus() == Enums.ApplicationStatus.SELECTED
                            || a.getStatus() == Enums.ApplicationStatus.JOINED).count());
                    return m;
                }).toList();
    }

    public record Participation(Boolean appeared, Enums.ApplicationStatus status, String remarks) {}

    @PutMapping("/applications/{id}")
    public Map<String, Object> participation(@PathVariable Long id, @RequestBody Participation p,
                                             @RequestParam(required = false) String department) {
        String d = dept(department);
        Application a = applicationRepo.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (!d.equalsIgnoreCase(a.getStudent().getDepartment()))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Student is not in your department");
        return applications.adminView(applications.updateStatus(id, p.status(), p.remarks(), p.appeared()));
    }
}
