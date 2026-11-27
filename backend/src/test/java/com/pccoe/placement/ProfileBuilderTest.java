package com.pccoe.placement;

import com.pccoe.placement.model.Student;
import com.pccoe.placement.model.StudentProfile;
import com.pccoe.placement.repo.StudentRepository;
import com.pccoe.placement.service.ProfileBuilderService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.web.server.ResponseStatusException;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/** Step 5: resume profile limits, completeness and placement-cell locking. */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:proftest;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "app.storage.documents-dir=target/proftest-storage/docs",
        "app.storage.logos-dir=target/proftest-storage/logos",
        "app.email-import.enabled=false"
})
class ProfileBuilderTest {
    @Autowired ProfileBuilderService builder;
    @Autowired StudentRepository students;

    @SuppressWarnings("unchecked")
    @Test
    void editingCompletenessAndLocking() {
        Student s = students.findByPrnIgnoreCase("23CE1001").orElseThrow();
        int before = ((ProfileBuilderService.Completeness) builder.view(s).get("completeness")).score();

        StudentProfile in = new StudentProfile();
        in.setHeadline("Backend developer");
        in.setSummary("Java and Spring Boot.");
        in.setSkills(List.of("Java", "Spring", "SQL", "React", "Docker", "Java"));
        in.setProjects(List.of(Map.of("title", "PlaceHub", "link", "javascript:alert(1)")));
        assertThrows(ResponseStatusException.class, () -> builder.save(s, in), "only https links");
        in.setProjects(List.of(Map.of("title", "PlaceHub", "link", "https://github.com/x/placehub", "evil", "dropped")));
        in.setSchooling(Map.of("tenthPercent", "120"));
        assertThrows(ResponseStatusException.class, () -> builder.save(s, in));
        in.setSchooling(Map.of("tenthPercent", "88", "twelfthPercent", "79"));
        in.setLinks(Map.of("github", "https://github.com/x"));
        Map<String, Object> v = builder.save(s, in);
        StudentProfile p = (StudentProfile) v.get("profile");
        assertEquals(5, p.getSkills().size(), "duplicates removed");
        assertFalse(p.getProjects().get(0).containsKey("evil"));
        int after = ((ProfileBuilderService.Completeness) v.get("completeness")).score();
        assertTrue(after > before, before + " -> " + after);

        builder.verify(s.getId(), "schooling", true, "admin");
        StudentProfile change = new StudentProfile();
        change.setSkills(p.getSkills());
        change.setProjects(p.getProjects());
        change.setSchooling(Map.of("tenthPercent", "95", "twelfthPercent", "79"));
        ResponseStatusException e = assertThrows(ResponseStatusException.class, () -> builder.save(s, change));
        assertEquals(409, e.getStatusCode().value());
        change.setSchooling(Map.of("tenthPercent", "88", "twelfthPercent", "79"));
        builder.save(s, change);   // unchanged locked section is fine
        builder.verify(s.getId(), "schooling", false, "admin");
        change.setSchooling(Map.of("tenthPercent", "95", "twelfthPercent", "79"));
        assertEquals("95", ((StudentProfile) builder.save(s, change).get("profile")).getSchooling().get("tenthPercent"));
    }
}
