package com.pccoe.placement;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Step 2: in-app registration forms with custom questions, answers in exports, and the resume book ZIP. */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:regtest;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "app.storage.documents-dir=target/regtest-storage/docs",
        "app.storage.logos-dir=target/regtest-storage/logos",
        "app.auth.staff-mfa-required=false",
        "app.email-import.enabled=false"
})
@AutoConfigureMockMvc
class RegistrationFormTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;

    private Cookie login(String url, Map<String, String> body) throws Exception {
        var res = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(url)
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)))
                .andExpect(status().isOk()).andReturn().getResponse();
        return Objects.requireNonNull(res.getCookie("PH_SESSION"));
    }

    private JsonNode send(String method, String url, Object body, Cookie c, int expect) throws Exception {
        var req = org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request(org.springframework.http.HttpMethod.valueOf(method), url)
                .cookie(c).header("X-Requested-With", "PlaceHub").contentType(MediaType.APPLICATION_JSON)
                .content(body == null ? "" : json.writeValueAsString(body));
        String res = mvc.perform(req).andExpect(status().is(expect)).andReturn().getResponse().getContentAsString();
        return res.isBlank() ? null : json.readTree(res);
    }

    @Test
    void studentAnswersFlowIntoExportsAndResumeBook() throws Exception {
        Cookie admin = login("/api/auth/login", Map.of("username", "admin", "password", "admin123"));
        long companyId = json.readTree(mvc.perform(get("/api/companies").cookie(admin)).andReturn().getResponse().getContentAsString())
                .get(0).get("company").get("id").asLong();

        Map<String, Object> opp = new LinkedHashMap<>();
        opp.put("company", Map.of("id", companyId));
        opp.put("role", "Test Engineer");
        opp.put("jobType", "FULL_TIME");
        opp.put("packageLpa", 6.0);
        opp.put("registrationDeadline", LocalDateTime.now().plusDays(5).withNano(0).toString());

        // A pick-one question needs at least two options
        opp.put("registrationQuestions", List.of(Map.of("label", "City", "type", "CHOICE", "options", List.of("Pune"), "required", true)));
        send("POST", "/api/admin/opportunities", opp, admin, 400);

        opp.put("registrationQuestions", List.of(
                Map.of("label", "Willing to relocate?", "type", "YES_NO", "required", true),
                Map.of("label", "City", "type", "CHOICE", "options", List.of("Pune", "Mumbai", " "), "required", true),
                Map.of("label", "GitHub", "type", "LINK", "required", false),
                Map.of("label", "Note", "type", "TEXT", "required", false)));
        JsonNode created = send("POST", "/api/admin/opportunities", opp, admin, 200);
        long id = created.get("id").asLong();
        JsonNode qs = created.get("registrationQuestions");
        assertEquals(4, qs.size());
        assertEquals(2, qs.get(1).get("options").size(), "blank options are dropped");
        String relocate = qs.get(0).get("id").asText(), city = qs.get(1).get("id").asText(),
                github = qs.get(2).get("id").asText(), note = qs.get(3).get("id").asText();
        assertFalse(relocate.isBlank());
        send("POST", "/api/admin/opportunities/" + id + "/publish", null, admin, 200);

        Cookie student = login("/api/auth/student-login", Map.of("prn", "23ME1001", "password", "student123"));
        String apply = "/api/student/opportunities/" + id + "/apply";
        // Missing a required answer
        send("POST", apply, Map.of("answers", Map.of(city, "Pune")), student, 400);
        // Not one of the options
        send("POST", apply, Map.of("answers", Map.of(relocate, "Yes", city, "Delhi")), student, 400);
        // Not an https link
        send("POST", apply, Map.of("answers", Map.of(relocate, "Yes", city, "Pune", github, "javascript:alert(1)")), student, 400);
        JsonNode ok = send("POST", apply, Map.of("answers", Map.of(relocate, "Yes", city, "Mumbai", github, "https://github.com/demo",
                note, "=HYPERLINK(\"http://evil\")", "unknown", "dropped")), student, 200);
        assertEquals("Mumbai", ok.get("application").get("answers").get(city).asText());
        assertNull(ok.get("application").get("answers").get("unknown"), "answers to unknown questions are not stored");

        JsonNode manage = json.readTree(mvc.perform(get("/api/admin/opportunities/" + id).cookie(admin)).andReturn().getResponse().getContentAsString());
        JsonNode app = manage.get("applications").get(0);
        assertEquals("Yes", app.get("answers").get(relocate).asText());
        assertEquals("23ME1001", app.get("student").get("prn").asText());

        // Students can't download the resume book
        mvc.perform(get("/api/admin/opportunities/" + id + "/resume-book").cookie(student)).andExpect(status().isForbidden());

        var res = mvc.perform(get("/api/admin/opportunities/" + id + "/resume-book").cookie(admin))
                .andExpect(status().isOk()).andReturn().getResponse();
        assertEquals("1", res.getHeader("X-Resume-Count"));
        Map<String, byte[]> files = new LinkedHashMap<>();
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(res.getContentAsByteArray()))) {
            for (ZipEntry e; (e = zip.getNextEntry()) != null; ) files.put(e.getName(), zip.readAllBytes());
        }
        assertTrue(files.keySet().stream().anyMatch(n -> n.contains("/resumes/23ME1001_")), files.keySet().toString());
        String csv = files.entrySet().stream().filter(e -> e.getKey().endsWith("registrations.csv")).findFirst().map(e -> new String(e.getValue(), StandardCharsets.UTF_8)).orElseThrow();
        assertTrue(csv.contains("\"Willing to relocate?\""));
        assertTrue(csv.contains("\"Mumbai\""));
        assertTrue(csv.contains("\"'=HYPERLINK"), "spreadsheet formulas typed by students are neutralised");

        // Filter by status: nobody is shortlisted yet, so no resumes
        var none = mvc.perform(get("/api/admin/opportunities/" + id + "/resume-book?status=SHORTLISTED").cookie(admin)).andReturn().getResponse();
        assertEquals("0", none.getHeader("X-Resume-Count"));
    }
}
