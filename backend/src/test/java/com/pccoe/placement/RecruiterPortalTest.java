package com.pccoe.placement;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pccoe.placement.model.Enums;
import com.pccoe.placement.repo.OfferRepository;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Step 4: company sign-up, approval, JNF review and the recruiter's own applicants only. */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:rectest;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "app.storage.documents-dir=target/rectest-storage/docs",
        "app.storage.logos-dir=target/rectest-storage/logos",
        "app.auth.staff-mfa-required=false",
        "app.auth.dev-show-code=true",
        "app.email-import.enabled=false"
})
@AutoConfigureMockMvc
class RecruiterPortalTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired OfferRepository offers;

    private JsonNode call(HttpMethod m, String url, Object body, Cookie c, int expect) throws Exception {
        var req = request(m, url).header("X-Requested-With", "PlaceHub").contentType(MediaType.APPLICATION_JSON)
                .content(body == null ? "" : json.writeValueAsString(body));
        if (c != null) req.cookie(c);
        String res = mvc.perform(req).andExpect(status().is(expect)).andReturn().getResponse().getContentAsString();
        return res.isBlank() ? null : json.readTree(res);
    }

    private Cookie login(String user, String pw) throws Exception {
        var res = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("username", user, "password", pw)))).andExpect(status().isOk()).andReturn().getResponse();
        return Objects.requireNonNull(res.getCookie("PH_SESSION"));
    }

    @Test
    void companySignupApprovalAndScopedAccess() throws Exception {
        Map<String, Object> signup = new LinkedHashMap<>(Map.of("companyName", "CloudPeak Software", "website", "https://cloudpeak.example.com",
                "contactName", "Arjun Rao", "designation", "HR", "email", "arjun@gmail.com", "phone", "9800000000", "password", "Hiring2026x"));
        call(HttpMethod.POST, "/api/public/recruiters/signup", signup, null, 400);          // personal email
        signup.put("email", "someone@pccoepune.org");
        call(HttpMethod.POST, "/api/public/recruiters/signup", signup, null, 400);          // college email
        signup.put("email", "arjun@cloudpeak.example.com");
        signup.put("password", "short1");
        call(HttpMethod.POST, "/api/public/recruiters/signup", signup, null, 400);          // weak password
        signup.put("password", "Hiring2026x");
        JsonNode s = call(HttpMethod.POST, "/api/public/recruiters/signup", signup, null, 200);
        String code = s.get("devCode").asText();
        call(HttpMethod.POST, "/api/public/recruiters/signup", signup, null, 409);          // duplicate

        JsonNode early = call(HttpMethod.POST, "/api/auth/login", Map.of("username", "arjun@cloudpeak.example.com", "password", "Hiring2026x"), null, 403);
        assertTrue(early.get("error").asText().contains("Verify your email"));
        call(HttpMethod.POST, "/api/auth/login", Map.of("username", "arjun@cloudpeak.example.com", "password", "wrong-pass-1"), null, 401);

        call(HttpMethod.POST, "/api/public/recruiters/verify", Map.of("email", "arjun@cloudpeak.example.com", "code", code.equals("000000") ? "111111" : "000000"), null, 400);
        assertEquals("PENDING_APPROVAL", call(HttpMethod.POST, "/api/public/recruiters/verify", Map.of("email", "arjun@cloudpeak.example.com", "code", code), null, 200).get("status").asText());
        JsonNode waiting = call(HttpMethod.POST, "/api/auth/login", Map.of("username", "arjun@cloudpeak.example.com", "password", "Hiring2026x"), null, 403);
        assertTrue(waiting.get("error").asText().contains("waiting for approval"));

        Cookie admin = login("admin", "admin123");
        JsonNode list = call(HttpMethod.GET, "/api/admin/recruiters", null, admin, 200);
        JsonNode mine = null;
        for (JsonNode n : list) if (n.get("profile").get("email").asText().equals("arjun@cloudpeak.example.com")) mine = n;
        assertNotNull(mine);
        assertNotNull(mine.get("profile").get("companyId"), "matched to the existing company by name");
        call(HttpMethod.POST, "/api/admin/recruiters/" + mine.get("profile").get("id").asLong() + "/approve", Map.of(), admin, 200);

        Cookie rec = login("arjun@cloudpeak.example.com", "Hiring2026x");
        assertEquals("RECRUITER", call(HttpMethod.GET, "/api/auth/me", null, rec, 200).get("role").asText());
        assertEquals("CloudPeak Software", call(HttpMethod.GET, "/api/auth/me", null, rec, 200).get("company").get("name").asText());
        call(HttpMethod.GET, "/api/admin/opportunities", null, rec, 403);
        call(HttpMethod.GET, "/api/student/dashboard", null, rec, 403);

        JsonNode dash = call(HttpMethod.GET, "/api/recruiter/dashboard", null, rec, 200);
        JsonNode cloud = null;
        for (JsonNode d : dash.get("drives")) if (d.get("applications").asInt() > 0) cloud = d;
        assertNotNull(cloud);
        long driveId = cloud.get("opportunity").get("id").asLong();

        // Another company's drive and applicants are invisible
        JsonNode all = call(HttpMethod.GET, "/api/admin/opportunities", null, admin, 200);
        long other = -1;
        for (JsonNode n : all) if (!n.get("opportunity").get("company").get("name").asText().equals("CloudPeak Software")) other = n.get("opportunity").get("id").asLong();
        call(HttpMethod.GET, "/api/recruiter/drives/" + other, null, rec, 404);
        JsonNode otherDrive = call(HttpMethod.GET, "/api/admin/opportunities/" + other, null, admin, 200);
        if (otherDrive.get("applications").size() > 0)
            call(HttpMethod.PUT, "/api/recruiter/applications/" + otherDrive.get("applications").get(0).get("id").asLong(), Map.of("status", "SHORTLISTED"), rec, 404);

        JsonNode drive = call(HttpMethod.GET, "/api/recruiter/drives/" + driveId, null, rec, 200);
        JsonNode apps = drive.get("applications");
        List<JsonNode> registered = new ArrayList<>();
        for (JsonNode a : apps) if (a.get("status").asText().equals("REGISTERED")) registered.add(a);
        long appId = registered.get(0).get("id").asLong();
        call(HttpMethod.PUT, "/api/recruiter/applications/" + appId, Map.of("status", "JOINED"), rec, 400);
        assertEquals("SHORTLISTED", call(HttpMethod.PUT, "/api/recruiter/applications/" + appId, Map.of("status", "SHORTLISTED"), rec, 200).get("status").asText());

        // Results sheet: one selected, one unknown PRN
        String prn = registered.get(1).get("student").get("prn").asText();
        long app2 = registered.get(1).get("id").asLong();
        MockMultipartFile csv = new MockMultipartFile("file", "results.csv", "text/csv",
                ("PRN,Status,Remarks\n" + prn + ",Selected,Great interview\n99XX9999,Selected,\n").getBytes());
        String res = mvc.perform(multipart("/api/recruiter/drives/" + driveId + "/results").file(csv).cookie(rec).header("X-Requested-With", "PlaceHub"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        JsonNode r = json.readTree(res);
        assertEquals(1, r.get("updated").asInt());
        assertEquals(1, r.get("errors").size());
        assertEquals(Enums.OfferStatus.PENDING, offers.findFirstByApplicationId(app2).orElseThrow().getStatus(), "a selection from the company creates the offer");

        // JNF: becomes a draft for the placement cell, invisible to students until published
        Map<String, Object> jnf = new LinkedHashMap<>();
        jnf.put("role", "Cloud Support Engineer");
        jnf.put("jobType", "FULL_TIME");
        jnf.put("packageLpa", 6.5);
        jnf.put("location", "Pune");
        jnf.put("status", "PUBLISHED");   // ignored
        jnf.put("registrationDeadline", LocalDateTime.now().plusDays(10).withNano(0).toString());
        jnf.put("recruiterNote", "Two rounds: online test and interview");
        JsonNode j = call(HttpMethod.POST, "/api/recruiter/jnf", jnf, rec, 200);
        assertEquals("DRAFT", j.get("status").asText());
        assertEquals("RECRUITER", j.get("source").asText());
        assertEquals("CloudPeak Software", j.get("company").get("name").asText());
        Cookie student = mvc.perform(post("/api/auth/student-login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"prn\":\"23ME1001\",\"password\":\"student123\"}")).andReturn().getResponse().getCookie("PH_SESSION");
        call(HttpMethod.GET, "/api/student/opportunities/" + j.get("id").asLong(), null, student, 404);
        assertEquals("UNDER_REVIEW", call(HttpMethod.GET, "/api/recruiter/drives/" + j.get("id").asLong(), null, rec, 200).get("stage").asText());

        // Disabling the account ends access at the next login
        call(HttpMethod.POST, "/api/admin/recruiters/" + mine.get("profile").get("id").asLong() + "/status", Map.of("status", "DISABLED", "note", "Left company"), admin, 200);
        call(HttpMethod.POST, "/api/auth/login", Map.of("username", "arjun@cloudpeak.example.com", "password", "Hiring2026x"), null, 403);
    }
}
