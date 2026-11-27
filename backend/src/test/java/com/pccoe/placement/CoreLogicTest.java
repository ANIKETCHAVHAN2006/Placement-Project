package com.pccoe.placement;

import com.pccoe.placement.importing.ExtractedNotice;
import com.pccoe.placement.importing.RuleBasedNoticeExtractor;
import com.pccoe.placement.model.Company;
import com.pccoe.placement.model.Opportunity;
import com.pccoe.placement.model.Student;
import com.pccoe.placement.service.EligibilityService;
import com.pccoe.placement.service.NaturalSearch;
import com.pccoe.placement.model.Enums;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CoreLogicTest {

    @Test
    void extractsTheSpecExampleMessage() {
        var x = new RuleBasedNoticeExtractor().extract(null,
                "XYZ Technologies is visiting PCCOE for Mechanical Engineering students of 2027 batch. Package 6 LPA. Register before 5 PM tomorrow.",
                LocalDateTime.of(2026, 11, 2, 10, 0));
        ExtractedNotice n = x.notice();
        assertEquals("XYZ Technologies", n.companyName);
        assertEquals(6.0, n.packageLpa);
        assertEquals(List.of("Mechanical Engineering"), n.departments);
        assertEquals(List.of(2027), n.passoutYears);
        assertEquals(List.of("PCCOE"), n.colleges);
        assertEquals(LocalDateTime.of(2026, 11, 3, 17, 0), n.registrationDeadline);
        assertTrue(n.lowConfidenceFields.contains("role"));
    }

    @Test
    void eligibilityExplainsEveryFailedCriterion() {
        Student s = new Student();
        s.setDepartment("Mechanical Engineering");
        s.setCollege("PCCOE");
        s.setPassoutYear(2027);
        s.setCgpa(7.8);
        s.setActiveBacklogs(1);
        Opportunity o = new Opportunity();
        o.setEligibleDepartments("Computer Engineering,Information Technology");
        o.setEligiblePassoutYears("2027");
        o.setMinCgpa(8.0);
        o.setActiveBacklogsAllowed(false);
        var r = new EligibilityService().evaluate(s, o);
        assertFalse(r.eligible());
        assertEquals(3, r.reasons().size());

        o.setEligibleDepartments("Mechanical Engineering");
        o.setMinCgpa(7.0);
        s.setActiveBacklogs(0);
        assertTrue(new EligibilityService().evaluate(s, o).eligible());
    }

    @Test
    void naturalLanguageSearch() {
        var q = NaturalSearch.parse("Show mechanical internships in Pune with stipend above ₹15,000");
        assertTrue(q.departments().contains("Mechanical Engineering"));
        assertEquals("pune", q.location());
        assertEquals(15000, q.minStipend());
        Company c = new Company();
        c.setName("GreenLeaf Robotics");
        Opportunity o = new Opportunity();
        o.setCompany(c);
        o.setRole("Robotics Intern");
        o.setJobType(Enums.JobType.INTERNSHIP);
        o.setLocation("Pune");
        o.setStipendPerMonth(20000);
        o.setEligibleDepartments("Mechanical Engineering");
        assertTrue(NaturalSearch.matches(q, o));
        o.setStipendPerMonth(10000);
        assertFalse(NaturalSearch.matches(q, o));
    }
}
