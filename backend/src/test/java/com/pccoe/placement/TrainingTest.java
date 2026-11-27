package com.pccoe.placement;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pccoe.placement.model.Opportunity;
import com.pccoe.placement.repo.OpportunityRepository;
import com.pccoe.placement.repo.StudentRepository;
import com.pccoe.placement.service.EligibilityService;
import com.pccoe.placement.service.TrainingService;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;

import java.time.*;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Change 5: training sessions, attendance by rotating QR / code, and the minimum-attendance rule. */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:trainingtest;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "app.storage.documents-dir=target/trainingtest-storage/docs",
        "app.storage.logos-dir=target/trainingtest-storage/logos",
        "app.auth.staff-mfa-required=false",
        "app.email-import.enabled=false"
})
@AutoConfigureMockMvc
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class TrainingTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired TrainingService training;
    @Autowired EligibilityService eligibility;
    @Autowired StudentRepository students;
    @Autowired OpportunityRepository opportunities;

    static Long openSession;

    private Cookie staff(String u, String p) throws Exception {
        return Objects.requireNonNull(mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("username", u, "password", p)))).andReturn().getResponse().getCookie("PH_SESSION"));
    }

    private Cookie student(String prn) throws Exception {
        return Objects.requireNonNull(mvc.perform(post("/api/auth/student-login").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("prn", prn, "password", "student123")))).andReturn().getResponse().getCookie("PH_SESSION"), "student login");
    }

    private JsonNode call(HttpMethod m, String url, Object body, Cookie c, int expect) throws Exception {
        var req = request(m, url).header("X-Requested-With", "PlaceHub").contentType(MediaType.APPLICATION_JSON)
                .content(body == null ? "" : json.writeValueAsString(body));
        if (c != null) req.cookie(c);
        String r = mvc.perform(req).andExpect(status().is(expect)).andReturn().getResponse().getContentAsString();
        return r.isBlank() ? null : json.readTree(r);
    }

    private static Map<String, Object> session(String title, LocalDateTime start, int minutes, List<String> depts, Integer batch) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("title", title);
        m.put("category", "APTITUDE");
        m.put("startsAt", start.toString());
        m.put("endsAt", start.plusMinutes(minutes).toString());
        m.put("venue", "Seminar Hall");
        m.put("departments", depts);
        m.put("passoutYear", batch);
        m.put("notifyStudents", false);
        return m;
    }

    private LocalDateTime now() { return LocalDateTime.now(ZoneId.of("Asia/Kolkata")).withNano(0); }

    @Test @Order(1)
    void scanTheProjectorQr() throws Exception {
        Cookie admin = staff("admin", "admin123");
        JsonNode s = call(HttpMethod.POST, "/api/staff/training", session("Quant basics", now().minusMinutes(10), 60, List.of("Mechanical Engineering"), 2027), admin, 200);
        openSession = s.get("id").asLong();
        assertFalse(s.has("secret"), "the QR key never leaves the server");

        JsonNode live = call(HttpMethod.GET, "/api/staff/training/" + openSession + "/live", null, admin, 200);
        assertEquals("OPEN", live.get("state").asText());
        String url = live.get("url").asText();
        assertTrue(url.contains("/attend/" + openSession + "?t="), url);
        String token = url.substring(url.indexOf("?t=") + 3);

        Cookie aarav = student("23ME1001");
        JsonNode ok = call(HttpMethod.POST, "/api/student/training/" + openSession + "/attend", Map.of("token", token), aarav, 200);
        assertFalse(ok.get("alreadyMarked").asBoolean());
        assertTrue(call(HttpMethod.POST, "/api/student/training/" + openSession + "/attend", Map.of("token", token), aarav, 200).get("alreadyMarked").asBoolean());

        // Another Mechanical 2027 student types the 6-digit code instead.
        String other = students.findAll().stream().filter(x -> "Mechanical Engineering".equals(x.getDepartment()) && Integer.valueOf(2027).equals(x.getPassoutYear())
                && !x.getPrn().equals("23ME1001") && x.isEmailVerified()).findFirst().orElseThrow().getPrn();
        Cookie second = student(other);
        call(HttpMethod.POST, "/api/student/training/" + openSession + "/attend", Map.of("code", live.get("code").asText()), second, 200);
        call(HttpMethod.POST, "/api/student/training/" + openSession + "/attend", Map.of("code", "000000x"), second, 400);

        JsonNode sheet = call(HttpMethod.GET, "/api/staff/training/" + openSession, null, admin, 200);
        long present = 0;
        for (JsonNode r : sheet.get("students")) if (r.get("present").asBoolean()) present++;
        assertEquals(2, present);
        assertEquals("QR", sheet.get("students").get(0).get("method").asText().equals("QR") ? "QR" : sheet.get("students").get(1).get("method").asText());
    }

    @Test @Order(2)
    void aForwardedCodeStopsWorkingWithinAMinute() throws Exception {
        Cookie admin = staff("admin", "admin123");
        String url = call(HttpMethod.GET, "/api/staff/training/" + openSession + "/live", null, admin, 200).get("url").asText();
        String token = url.substring(url.indexOf("?t=") + 3);
        Clock real = (Clock) ReflectionTestUtils.getField(training, "clock");
        try {
            ReflectionTestUtils.setField(training, "clock", Clock.offset(real, Duration.ofSeconds(65)));
            String late = students.findAll().stream().filter(x -> "Mechanical Engineering".equals(x.getDepartment()) && Integer.valueOf(2027).equals(x.getPassoutYear())
                    && x.isEmailVerified()).skip(2).findFirst().orElseThrow().getPrn();
            JsonNode err = call(HttpMethod.POST, "/api/student/training/" + openSession + "/attend", Map.of("token", token), student(late), 400);
            assertTrue(err.toString().contains("expired"), err.toString());
        } finally {
            ReflectionTestUtils.setField(training, "clock", real);
        }
    }

    @Test @Order(3)
    void onlyTheRightStudentsAndTheRightTime() throws Exception {
        Cookie admin = staff("admin", "admin123");
        long comp = call(HttpMethod.POST, "/api/staff/training", session("Java for Computer", now().minusMinutes(5), 60, List.of("Computer Engineering"), null), admin, 200).get("id").asLong();
        String t = call(HttpMethod.GET, "/api/staff/training/" + comp + "/live", null, admin, 200).get("url").asText().split("\\?t=")[1];
        call(HttpMethod.POST, "/api/student/training/" + comp + "/attend", Map.of("token", t), student("23ME1001"), 403);

        long later = call(HttpMethod.POST, "/api/staff/training", session("Next week", now().plusDays(7), 60, List.of(), null), admin, 200).get("id").asLong();
        JsonNode live = call(HttpMethod.GET, "/api/staff/training/" + later + "/live", null, admin, 200);
        assertEquals("UPCOMING", live.get("state").asText());
        assertFalse(live.has("url"), "no QR before the session opens");

        // Coordinators: sessions only for their branch, and only their branch's students.
        Cookie coord = staff("coord.comp", "coord123");
        JsonNode mine = call(HttpMethod.POST, "/api/staff/training", session("Comp-only DSA", now().plusDays(1), 60, List.of("Mechanical Engineering"), null), coord, 200);
        assertEquals("[\"Computer Engineering\"]", mine.get("departments").toString(), "a coordinator's session is for their own branch");
        call(HttpMethod.GET, "/api/staff/training/" + openSession, null, coord, 404);
        call(HttpMethod.POST, "/api/staff/training/" + comp + "/mark", Map.of("prn", "23ME1001"), coord, 404);
    }

    @Test @Order(4)
    void minimumAttendanceBlocksRegistration() throws Exception {
        Cookie admin = staff("admin", "admin123");
        var aarav = students.findByPrnIgnoreCase("23ME1001").orElseThrow();
        Opportunity job = opportunities.findAll().stream()
                .filter(o -> o.getJobType() != com.pccoe.placement.model.Enums.JobType.INTERNSHIP && eligibility.evaluate(aarav, o).eligible())
                .findFirst().orElseThrow(() -> new AssertionError("need an open job Aarav qualifies for"));

        // Three compulsory Mechanical sessions already held; Aarav attended one of them.
        List<Long> held = new ArrayList<>();
        for (int i = 1; i <= 3; i++)
            held.add(call(HttpMethod.POST, "/api/staff/training", session("Past session " + i, now().minusDays(i).minusHours(3), 90, List.of("Mechanical Engineering"), 2027), admin, 200).get("id").asLong());
        call(HttpMethod.POST, "/api/staff/training/" + held.get(0) + "/mark", Map.of("prn", "23ME1001"), admin, 200);

        JsonNode policy = call(HttpMethod.GET, "/api/admin/policy", null, admin, 200);
        ((com.fasterxml.jackson.databind.node.ObjectNode) policy).put("trainingMinPercent", 75);
        call(HttpMethod.PUT, "/api/admin/policy", policy, admin, 200);

        var r = eligibility.evaluate(aarav, job);
        assertFalse(r.eligible());
        var check = r.checks().stream().filter(c -> c.criterion().equals("Training attendance")).findFirst().orElseThrow();
        assertEquals("33% (1 of 3)", check.yours());
        assertEquals("At least 75% of compulsory sessions", check.required());

        JsonNode mine = call(HttpMethod.GET, "/api/student/training", null, student("23ME1001"), 200);
        assertEquals(33, mine.get("attendance").get("percent").asInt());

        call(HttpMethod.POST, "/api/staff/training/" + held.get(1) + "/mark", Map.of("prn", "23ME1001"), admin, 200);
        call(HttpMethod.POST, "/api/staff/training/" + held.get(2) + "/mark", Map.of("prn", "23ME1001"), admin, 200);
        assertTrue(eligibility.evaluate(aarav, job).eligible(), "100% now");

        JsonNode report = call(HttpMethod.GET, "/api/staff/training/report?passoutYear=2027&department=Mechanical Engineering", null, admin, 200);
        JsonNode first = report.get("students").get(0);
        assertEquals(0, first.get("percent").asInt(), "lowest attendance first");

        ((com.fasterxml.jackson.databind.node.ObjectNode) policy).put("trainingMinPercent", 101);
        call(HttpMethod.PUT, "/api/admin/policy", policy, admin, 400);
        ((com.fasterxml.jackson.databind.node.ObjectNode) policy).put("trainingMinPercent", 0);
        call(HttpMethod.PUT, "/api/admin/policy", policy, admin, 200);
    }
}
