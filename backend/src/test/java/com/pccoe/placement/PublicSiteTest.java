package com.pccoe.placement;

import com.pccoe.placement.model.*;
import com.pccoe.placement.repo.*;
import com.pccoe.placement.service.PublicSiteService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.web.server.ResponseStatusException;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/** Step 9: public statistics are correct aggregates; the gallery only shows consenting students and never packages. */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:sitetest;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "app.storage.documents-dir=target/sitetest-storage/docs",
        "app.storage.logos-dir=target/sitetest-storage/logos",
        "app.email-import.enabled=false"
})
class PublicSiteTest {
    @Autowired PublicSiteService site;
    @Autowired RecruiterEnquiryRepository enquiries;

    private static Student st(String prn, String dept, Enums.PlacementStatus ps) {
        Student s = new Student(); s.setPrn(prn); s.setDepartment(dept); s.setPassoutYear(2030); s.setPlacementStatus(ps); return s;
    }
    private static Placement pl(String prn, String dept, String co, double lpa, Enums.JobType t) {
        Placement p = new Placement(); p.setPrn(prn); p.setStudentName(prn); p.setDepartment(dept); p.setCompanyName(co); p.setPackageLpa(lpa); p.setJobType(t); p.setPassoutYear(2030); return p;
    }

    @Test
    void statsMath() {
        List<Student> all = List.of(st("A", "Comp", Enums.PlacementStatus.PLACED), st("B", "Comp", Enums.PlacementStatus.PLACED), st("C", "Comp", Enums.PlacementStatus.NOT_PLACED),
                st("D", "Mech", Enums.PlacementStatus.PLACED), st("E", "Mech", Enums.PlacementStatus.HIGHER_STUDIES));
        List<Placement> ps = List.of(pl("A", "Comp", "X", 6, Enums.JobType.FULL_TIME), pl("A", "Comp", "Y", 12, Enums.JobType.FULL_TIME),
                pl("B", "Comp", "X", 4, Enums.JobType.FULL_TIME), pl("D", "Mech", "Z", 5, Enums.JobType.FULL_TIME), pl("C", "Comp", "W", 0.2, Enums.JobType.INTERNSHIP));
        var s = PublicSiteServiceAccess.stats(all, ps, 2030, null);
        assertEquals(4, s.students(), "higher-studies students are not counted");
        assertNull(PublicSiteServiceAccess.stats(List.of(), ps, 2030, null).placementPercent(), "no student list, no percentage");
        assertEquals(3, s.placed());
        assertEquals(75.0, s.placementPercent());
        assertEquals(4, s.offers());
        assertEquals(12.0, s.highestLpa());
        assertEquals(5.0, s.medianLpa(), "median of each student's best offer: 4, 5, 12");
        assertEquals(7.0, s.averageLpa());
        assertEquals(1, s.internships());
        var comp = PublicSiteServiceAccess.stats(all, ps, 2030, "Comp");
        assertEquals(66.7, comp.placementPercent());
        assertEquals(8.0, comp.medianLpa());
    }

    @Test
    void galleryAndEnquiries() {
        List<Map<String, Object>> g = site.gallery();
        assertFalse(g.isEmpty());
        g.forEach(m -> { assertFalse(m.containsKey("packageLpa")); assertFalse(m.containsKey("prn")); });
        Map<String, Object> rec = site.record(null);
        assertNotNull(rec.get("summary"));
        assertFalse(((List<?>) rec.get("departments")).isEmpty());

        long before = enquiries.count();
        site.enquiry(new PublicSiteService.Enquiry("Bot Co", "x", "x@x.com", null, null, null, "spam", "http://spam"), "9.9.9.9");
        assertEquals(before, enquiries.count(), "honeypot submissions are silently dropped");
        assertThrows(ResponseStatusException.class, () -> site.enquiry(new PublicSiteService.Enquiry("Co", "Me", "not-an-email", null, null, null, null, null), "1.1.1.1"));
        for (int i = 0; i < 5; i++) site.enquiry(new PublicSiteService.Enquiry("Co " + i, "Me", "me@co.example.com", null, null, null, null, null), "2.2.2.2");
        assertThrows(ResponseStatusException.class, () -> site.enquiry(new PublicSiteService.Enquiry("Co 6", "Me", "me@co.example.com", null, null, null, null, null), "2.2.2.2"));
    }
}
