package com.pccoe.placement;

import com.pccoe.placement.model.*;
import com.pccoe.placement.repo.*;
import com.pccoe.placement.service.HelpDeskService;
import com.pccoe.placement.service.PrepService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/** Step 8: mock tests are scored on the server without leaking answers; experiences need approval; help desk scoping. */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:preptest;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "app.storage.documents-dir=target/preptest-storage/docs",
        "app.storage.logos-dir=target/preptest-storage/logos",
        "app.email-import.enabled=false"
})
class PrepHelpTest {
    @Autowired PrepService prep;
    @Autowired HelpDeskService help;
    @Autowired StudentRepository students;
    @Autowired UserRepository users;
    @Autowired MockTestRepository tests;
    @Autowired MockAttemptRepository attempts;

    @SuppressWarnings("unchecked")
    @Test
    void mockTestScoring() {
        Student s = students.findByPrnIgnoreCase("23CE1001").orElseThrow();
        MockTest t = tests.findByPublishedTrueOrderByCreatedAtDesc().get(0);
        Map<String, Object> started = prep.start(s, t.getId());
        List<Map<String, Object>> qs = (List<Map<String, Object>>) started.get("questions");
        assertFalse(qs.isEmpty());
        qs.forEach(q -> assertFalse(q.containsKey("answer"), "answers never go to the browser before submitting"));
        assertEquals(started.get("attemptId"), prep.start(s, t.getId()).get("attemptId"), "re-opening resumes the same attempt");

        Long attempt = (Long) started.get("attemptId");
        Map<String, String> answers = new HashMap<>();
        for (Map<String, String> q : t.getQuestions()) answers.put(q.get("id"), q.get("answer"));
        answers.put(t.getQuestions().get(0).get("id"), "3");   // one wrong
        answers.put("evil", "x");
        Map<String, Object> r = prep.submit(s, attempt, answers);
        assertEquals(t.getQuestionCount() - 1, r.get("score"));
        assertThrows(ResponseStatusException.class, () -> prep.submit(s, attempt, answers), "can't submit twice");

        // Late submission: only answers saved before time ran out count
        Long a2 = (Long) prep.start(s, t.getId()).get("attemptId");
        prep.saveProgress(s, a2, Map.of(t.getQuestions().get(1).get("id"), t.getQuestions().get(1).get("answer")));
        MockAttempt att = attempts.findById(a2).orElseThrow();
        att.setEndsAt(LocalDateTime.now().minusMinutes(5));
        attempts.save(att);
        Map<String, Object> late = prep.submit(s, a2, answers);
        assertEquals(true, late.get("late"));
        assertEquals(1, late.get("score"));

        // Another student's attempt is invisible
        Student other = students.findByPrnIgnoreCase("23ME1001").orElseThrow();
        assertThrows(ResponseStatusException.class, () -> prep.submit(other, a2, answers));

        // Admin validation: correct answer must point at an option
        assertThrows(ResponseStatusException.class, () -> prep.saveTest(null, new PrepService.TestInput("T", null, null, 10, true,
                List.of(Map.of("text", "Q", "o0", "a", "o1", "b", "answer", "5"))), "admin"));
    }

    @Test
    void experiencesNeedApprovalAndHelpDeskIsScoped() {
        Student s = students.findByPrnIgnoreCase("23CE1001").orElseThrow();
        assertThrows(ResponseStatusException.class, () -> prep.submitExperience(s, new PrepService.ExperienceInput("CloudPeak Software", "ASE", "2026", "EASY", "SELECTED", "", "too short", "", true)));
        InterviewExperience e = prep.submitExperience(s, new PrepService.ExperienceInput("CloudPeak Software", "ASE", "2026", "EASY", "SELECTED", "Test, TI, HR",
                "The process had three rounds and the interviewers focused on my project and SQL fundamentals for most of the time.", "Revise SQL", true));
        assertEquals("PENDING", e.getStatus());
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> visible = (List<Map<String, Object>>) prep.hub(s).get("experiences");
        assertTrue(visible.stream().noneMatch(x -> x.get("id").equals(e.getId())), "pending experiences are hidden");
        assertThrows(ResponseStatusException.class, () -> prep.review(e.getId(), false, "", "admin"), "rejection needs a reason");
        prep.review(e.getId(), true, null, "admin");
        @SuppressWarnings("unchecked")
        Map<String, Object> shown = ((List<Map<String, Object>>) prep.hub(s).get("experiences")).stream().filter(x -> x.get("id").equals(e.getId())).findFirst().orElseThrow();
        assertEquals("A PCCOE senior", shown.get("author"), "anonymous posts hide the name");
        assertFalse(shown.containsKey("studentId"));

        // Help desk
        Map<String, Object> t = help.open(s, "Resume upload fails", "DOCUMENTS", "My PDF is 3 MB but upload says too large.");
        Long id = ((Ticket) t.get("ticket")).getId();
        User mech = users.findByUsernameIgnoreCase("coord.mech").orElseThrow();
        User admin = users.findByUsernameIgnoreCase("admin").orElseThrow();
        assertThrows(ResponseStatusException.class, () -> help.staffTicket(mech, id), "Computer student's ticket is not visible to the Mechanical coordinator");
        assertTrue(help.forStaff(mech, null).stream().noneMatch(x -> x.getId().equals(id)));
        help.staffReply(admin, id, "Please try again now, we raised the limit.", false);
        assertEquals("ANSWERED", help.ownTicket(s, id).getStatus());
        Student other = students.findByPrnIgnoreCase("23ME1001").orElseThrow();
        assertThrows(ResponseStatusException.class, () -> help.ownTicket(other, id));
        help.studentReply(s, id, "Works now, thanks!");
        assertTrue(help.ownTicket(s, id).isWaitingForStaff());
    }
}
