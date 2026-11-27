package com.pccoe.placement;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pccoe.placement.model.*;
import com.pccoe.placement.repo.*;
import com.pccoe.placement.service.FeedbackService;
import com.pccoe.placement.service.RecruiterService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Change 10: company feedback by private link or recruiter portal, reminders, averages, quotes for the website. */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:feedbacktest;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "app.storage.documents-dir=target/feedbacktest-storage/docs",
        "app.storage.logos-dir=target/feedbacktest-storage/logos",
        "app.email-import.enabled=false"
})
@AutoConfigureMockMvc
class FeedbackTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired FeedbackService feedback;
    @Autowired DriveFeedbackRepository repo;
    @Autowired OpportunityRepository opportunities;
    @Autowired UserRepository users;
    @Autowired RecruiterService recruiters;

    private JsonNode send(String url, Object body, int expect) throws Exception {
        String r = mvc.perform(post(url).header("X-Requested-With", "PlaceHub").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)))
                .andExpect(status().is(expect)).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return json.readTree(r);
    }

    @Test
    @SuppressWarnings("unchecked")
    void linkPortalAndOverview() throws Exception {
        User admin = users.findByUsernameIgnoreCase("admin").orElseThrow();
        // Seeded: three answers and one waiting
        Map<String, Object> ov = feedback.overview();
        assertEquals(3, ov.get("responses"));
        assertEquals(1, ((List<?>) ov.get("waiting")).size());
        assertEquals(4.0, ((Map<String, Object>) ov.get("averages")).get("overall"));
        assertEquals(1, feedback.publicQuotes().size());

        Set<Long> used = new HashSet<>();
        repo.findAll().forEach(f -> used.add(f.getOpportunityId()));
        Opportunity drive = opportunities.findAll().stream().filter(o -> !used.contains(o.getId()) && !o.getCompany().getName().startsWith("CloudPeak")).findFirst().orElseThrow();

        assertThrows(ResponseStatusException.class, () -> feedback.request(drive.getId(), "not-an-email", admin));
        String link = (String) feedback.request(drive.getId(), "hr@company.example.com", admin).get("link");
        String token = link.substring(link.lastIndexOf('/') + 1);
        assertNull(repo.findByOpportunityId(drive.getId()).orElseThrow().getTokenHash().equals(token) ? "plain" : null, "only the hash is stored");

        // A newer link replaces the old one
        String link2 = (String) feedback.request(drive.getId(), "hr@company.example.com", admin).get("link");
        mvc.perform(get("/api/public/feedback/" + token)).andExpect(status().isNotFound());
        String token2 = link2.substring(link2.lastIndexOf('/') + 1);
        mvc.perform(get("/api/public/feedback/" + token2)).andExpect(status().isOk());

        // Overall rating required, ratings 1-5
        send("/api/public/feedback/" + token2, Map.of("technical", 4), 400);
        send("/api/public/feedback/" + token2, Map.of("overall", 9), 400);
        Map<String, Object> answer = new HashMap<>(Map.of("overall", 5, "technical", 4, "communication", 3, "wouldReturn", "YES",
                "skillsGap", "Docker basics", "quote", "Great students", "allowQuote", true, "quoteApproved", true, "hiresNextYear", 6));
        JsonNode done = send("/api/public/feedback/" + token2, answer, 200);
        assertFalse(done.get("submittedAt").isNull());
        // The link is used up
        mvc.perform(get("/api/public/feedback/" + token2)).andExpect(status().isNotFound());
        DriveFeedback f = repo.findByOpportunityId(drive.getId()).orElseThrow();
        assertFalse(f.isQuoteApproved(), "a company can't approve its own quote");
        assertEquals("LINK", f.getSubmittedVia());
        assertThrows(ResponseStatusException.class, () -> feedback.request(drive.getId(), null, admin), "already answered");

        // Quote shows on the website only after approval
        int before = feedback.publicQuotes().size();
        feedback.approveQuote(f.getId(), true, admin);
        assertEquals(before + 1, feedback.publicQuotes().size());
        assertFalse(json.writeValueAsString(feedback.publicQuotes()).contains("Neha Joshi"), "no respondent names on the website");

        // Recruiter portal
        User hr = users.findByUsernameIgnoreCase("hr@cloudpeak.example.com").orElseThrow();
        Opportunity cp = opportunities.findAll().stream().filter(o -> o.getCompany().getName().startsWith("CloudPeak")).findFirst().orElseThrow();
        DriveFeedback in = new DriveFeedback();
        in.setOverall(4);
        in.setArrangements(5);
        feedback.submitByRecruiter(recruiters.ownDrive(hr, cp.getId()), in, hr);
        assertEquals("PORTAL", repo.findByOpportunityId(cp.getId()).orElseThrow().getSubmittedVia());
        assertThrows(ResponseStatusException.class, () -> feedback.submitByRecruiter(cp, in, hr), "only once");

        // Reminder: one, after 5 days, with a fresh link
        Opportunity third = opportunities.findAll().stream().filter(o -> repo.findByOpportunityId(o.getId()).isEmpty()).findFirst().orElseThrow();
        String l3 = (String) feedback.request(third.getId(), "x@company.example.com", admin).get("link");
        DriveFeedback w = repo.findByOpportunityId(third.getId()).orElseThrow();
        String oldHash = w.getTokenHash();
        feedback.sendReminders(LocalDateTime.now().plusDays(6));
        w = repo.findByOpportunityId(third.getId()).orElseThrow();
        assertNotNull(w.getReminderSentAt());
        assertNotEquals(oldHash, w.getTokenHash());
        LocalDateTime first = w.getReminderSentAt();
        feedback.sendReminders(LocalDateTime.now().plusDays(12));
        assertEquals(first, repo.findByOpportunityId(third.getId()).orElseThrow().getReminderSentAt(), "only one reminder");
        assertNotNull(l3);

        // Public pages don't need a login; the admin list does
        mvc.perform(get("/api/public/site/testimonials")).andExpect(status().isOk());
        mvc.perform(get("/api/admin/feedback")).andExpect(status().is4xxClientError());
    }
}
