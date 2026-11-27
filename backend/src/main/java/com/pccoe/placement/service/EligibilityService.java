package com.pccoe.placement.service;

import com.pccoe.placement.model.Enums;
import com.pccoe.placement.model.Opportunity;
import com.pccoe.placement.model.Student;
import com.pccoe.placement.util.Lists;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/** Compares a student's profile with an opportunity's eligibility rules and explains every failed rule. */
@Service
public class EligibilityService {
    private final PolicyService policy;

    /** Profile rules only (used in tests and import previews). */
    public EligibilityService() { this.policy = null; }

    /** Profile rules plus the placement policy and debarments. */
    @org.springframework.beans.factory.annotation.Autowired
    public EligibilityService(PolicyService policy) { this.policy = policy; }

    public record Check(String criterion, String required, String yours, boolean passed) {}

    public record Result(boolean eligible, List<Check> checks, List<String> reasons) {}

    public Result evaluate(Student s, Opportunity o) {
        List<Check> checks = new ArrayList<>();

        if (!Lists.split(o.getEligibleColleges()).isEmpty())
            checks.add(new Check("College", o.getEligibleColleges(), s.getCollege(),
                    Lists.allows(o.getEligibleColleges(), s.getCollege())));
        if (!Lists.split(o.getEligibleDepartments()).isEmpty())
            checks.add(new Check("Department", o.getEligibleDepartments(), s.getDepartment(),
                    Lists.allows(o.getEligibleDepartments(), s.getDepartment())));
        if (!Lists.split(o.getEligibleCourses()).isEmpty())
            checks.add(new Check("Course", o.getEligibleCourses(), s.getCourse(),
                    Lists.allows(o.getEligibleCourses(), s.getCourse())));
        if (!Lists.split(o.getEligiblePassoutYears()).isEmpty())
            checks.add(new Check("Pass-out year", o.getEligiblePassoutYears(), str(s.getPassoutYear()),
                    Lists.allows(o.getEligiblePassoutYears(), str(s.getPassoutYear()))));
        if (!Lists.split(o.getEligibleCurrentYears()).isEmpty())
            checks.add(new Check("Current year", o.getEligibleCurrentYears(), str(s.getCurrentYear()),
                    Lists.allows(o.getEligibleCurrentYears(), str(s.getCurrentYear()))));
        if (o.getMinCgpa() != null)
            checks.add(new Check("Minimum CGPA", String.valueOf(o.getMinCgpa()), str(s.getCgpa()),
                    s.getCgpa() != null && s.getCgpa() + 1e-9 >= o.getMinCgpa()));
        if (o.getMinPercentage() != null)
            checks.add(new Check("Minimum percentage", o.getMinPercentage() + "%", s.getPercentage() == null ? "-" : s.getPercentage() + "%",
                    s.getPercentage() != null && s.getPercentage() + 1e-9 >= o.getMinPercentage()));
        if (o.getMaxBacklogs() != null)
            checks.add(new Check("Maximum backlogs (total)", String.valueOf(o.getMaxBacklogs()), str(s.getTotalBacklogs()),
                    nz(s.getTotalBacklogs()) <= o.getMaxBacklogs()));
        if (Boolean.FALSE.equals(o.getActiveBacklogsAllowed()))
            checks.add(new Check("Active backlogs", "Not allowed", str(nz(s.getActiveBacklogs())),
                    nz(s.getActiveBacklogs()) == 0));
        if (Boolean.FALSE.equals(o.getDiplomaAllowed()))
            checks.add(new Check("Diploma (direct second year)", "Not allowed", s.isDiplomaHolder() ? "Yes" : "No",
                    !s.isDiplomaHolder()));
        if (Boolean.TRUE.equals(o.getUnplacedOnly()))
            checks.add(new Check("Placement status", "Not yet placed", s.getPlacementStatus() == Enums.PlacementStatus.PLACED ? "Placed" : "Not placed",
                    s.getPlacementStatus() != Enums.PlacementStatus.PLACED));
        if (o.getGenderRestriction() != null && !o.getGenderRestriction().isBlank())
            checks.add(new Check("Gender (as officially specified)", o.getGenderRestriction(), s.getGender(),
                    s.getGender() != null && o.getGenderRestriction().equalsIgnoreCase(s.getGender())));

        if (policy != null) checks.addAll(policy.checks(s, o));

        List<String> reasons = checks.stream().filter(c -> !c.passed())
                .map(c -> c.criterion().equals("Debarment") ? c.yours() : c.criterion() + ": requires " + c.required() + ", yours is " + (c.yours() == null ? "not available" : c.yours()))
                .toList();
        return new Result(reasons.isEmpty(), checks, reasons);
    }

    public boolean isEligible(Student s, Opportunity o) {
        return evaluate(s, o).eligible();
    }

    private static int nz(Integer i) { return i == null ? 0 : i; }
    private static String str(Object o) { return o == null ? null : String.valueOf(o); }
}
