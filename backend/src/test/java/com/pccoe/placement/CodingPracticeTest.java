package com.pccoe.placement;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pccoe.placement.repo.CodingAttemptRepository;
import com.pccoe.placement.service.CodingService;
import com.sun.net.httpserver.HttpServer;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Change 7: coding practice and timed tests. A stub runner stands in for runner/runner.py: code "CORRECT" passes every
 * test, "HALF" passes every other one, "WRONG" fails, "BROKEN" doesn't compile.
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:codingtest;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "app.storage.documents-dir=target/codingtest-storage/docs",
        "app.storage.logos-dir=target/codingtest-storage/logos",
        "app.auth.staff-mfa-required=false",
        "app.email-import.enabled=false",
        "app.coding.runner-token=stub-token"
})
@AutoConfigureMockMvc
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class CodingPracticeTest {
    static HttpServer stub;
    static volatile Map<String, Object> lastRequest;
    static volatile String lastToken;

    @DynamicPropertySource
    static void runner(DynamicPropertyRegistry r) throws Exception {
        stub = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        ObjectMapper m = new ObjectMapper();
        stub.createContext("/run", ex -> {
            lastToken = ex.getRequestHeaders().getFirst("X-Runner-Token");
            // like runner.py, accept only bodies with a Content-Length
            if (ex.getRequestHeaders().getFirst("Content-Length") == null) { ex.sendResponseHeaders(411, -1); ex.close(); return; }
            @SuppressWarnings("unchecked") Map<String, Object> req = m.readValue(ex.getRequestBody(), Map.class);
            lastRequest = req;
            String code = String.valueOf(req.get("code")).trim();
            @SuppressWarnings("unchecked") List<Map<String, String>> tests = (List<Map<String, String>>) req.get("tests");
            Map<String, Object> out = new LinkedHashMap<>();
            if (code.equals("BROKEN")) {
                out.put("compile", Map.of("ok", false, "output", "main.c:1: error: expected ';'"));
                out.put("results", List.of());
            } else {
                out.put("compile", Map.of("ok", true, "output", ""));
                List<Map<String, Object>> res = new ArrayList<>();
                for (int i = 0; i < tests.size(); i++) {
                    boolean pass = code.equals("CORRECT") || (code.equals("HALF") && i % 2 == 0);
                    String expected = tests.get(i).get("expected");
                    res.add(Map.of("status", pass ? (expected == null ? "OK" : "PASSED") : "WRONG_ANSWER", "passed", pass,
                            "timeMs", 12, "stdout", pass && expected != null ? expected : "nope\n", "stderr", ""));
                }
                out.put("results", res);
            }
            byte[] b = m.writeValueAsBytes(out);
            ex.getResponseHeaders().add("Content-Type", "application/json");
            ex.sendResponseHeaders(200, b.length);
            ex.getResponseBody().write(b);
            ex.close();
        });
        stub.start();
        r.add("app.coding.runner-url", () -> "http://127.0.0.1:" + stub.getAddress().getPort());
    }

    @AfterAll static void stop() { stub.stop(0); }

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired CodingService coding;
    @Autowired CodingAttemptRepository attempts;

    static Long problemId, testId, attemptId;

    private Cookie staff() throws Exception {
        return Objects.requireNonNull(mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("username", "admin", "password", "admin123")))).andReturn().getResponse().getCookie("PH_SESSION"));
    }

    private Cookie student(String prn) throws Exception {
        return Objects.requireNonNull(mvc.perform(post("/api/auth/student-login").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("prn", prn, "password", "student123")))).andReturn().getResponse().getCookie("PH_SESSION"));
    }

    private JsonNode call(HttpMethod m, String url, Object body, Cookie c, int expect) throws Exception {
        ((Map<?, ?>) ReflectionTestUtils.getField(coding, "lastRun")).clear();   // skip the 3-second gap between runs
        var req = request(m, url).header("X-Requested-With", "PlaceHub").contentType(MediaType.APPLICATION_JSON)
                .content(body == null ? "" : json.writeValueAsString(body));
        if (c != null) req.cookie(c);
        String r = mvc.perform(req).andExpect(status().is(expect)).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return r.isBlank() ? null : json.readTree(r);
    }

    private static Map<String, Object> code(String c, Long attempt) {
        Map<String, Object> m = new HashMap<>();
        m.put("language", "python");
        m.put("code", c);
        m.put("attemptId", attempt);
        return m;
    }

    @Test @Order(1)
    void adminCreatesProblemWithHiddenTests() throws Exception {
        Cookie a = staff();
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("title", "Double it");
        p.put("difficulty", "EASY");
        p.put("statement", "Print 2n.");
        p.put("samples", List.of(Map.of("input", "2\n", "output", "4\n")));
        p.put("hidden", List.of(Map.of("input", "SECRET-1\n", "output", "x\n"), Map.of("input", "SECRET-2\n", "output", "y\n"), Map.of("input", "", "output", "")));
        p.put("published", true);
        JsonNode r = call(HttpMethod.POST, "/api/admin/coding/problems", p, a, 200);
        problemId = r.get("id").asLong();
        assertEquals(2, r.get("hidden").size(), "blank tests are dropped");

        p.put("samples", List.of());
        assertEquals("Add at least one sample test", call(HttpMethod.POST, "/api/admin/coding/problems", p, a, 400).get("error").asText());

        JsonNode check = call(HttpMethod.POST, "/api/admin/coding/problems/" + problemId + "/check", code("CORRECT", null), a, 200);
        assertEquals(3, check.get("results").size(), "the reference check runs every test");
        assertEquals("stub-token", lastToken);

        call(HttpMethod.GET, "/api/admin/coding/problems", null, student("23ME1001"), 403);
    }

    @Test @Order(2)
    void studentNeverSeesHiddenTests() throws Exception {
        Cookie s = student("23ME1001");
        JsonNode ov = call(HttpMethod.GET, "/api/student/coding", null, s, 200);
        assertTrue(ov.get("runner").asBoolean());
        assertTrue(ov.get("problems").findValuesAsText("title").contains("Double it"));
        assertFalse(ov.toString().contains("SECRET"));

        JsonNode p = call(HttpMethod.GET, "/api/student/coding/problems/" + problemId, null, s, 200);
        assertEquals(2, p.get("hiddenCount").asInt());
        assertFalse(p.toString().contains("SECRET"), "hidden inputs must not reach students");

        // Run = samples only
        call(HttpMethod.POST, "/api/student/coding/problems/" + problemId + "/run", code("CORRECT", null), s, 200);
        assertEquals(1, ((List<?>) lastRequest.get("tests")).size());
        // custom input
        Map<String, Object> custom = code("CORRECT", null);
        custom.put("input", "7\n");
        JsonNode cr = call(HttpMethod.POST, "/api/student/coding/problems/" + problemId + "/run", custom, s, 200);
        assertEquals("OK", cr.get("results").get(0).get("status").asText());

        // Submit = samples + hidden; hidden results carry no output
        JsonNode sub = call(HttpMethod.POST, "/api/student/coding/problems/" + problemId + "/submit", code("HALF", null), s, 200);
        assertEquals(3, ((List<?>) lastRequest.get("tests")).size());
        assertEquals("WRONG_ANSWER", sub.get("submission").get("verdict").asText());
        assertEquals(2, sub.get("submission").get("passed").asInt());
        assertFalse(sub.get("tests").get(1).has("stdout"), "hidden test output stays hidden");
        assertTrue(sub.get("tests").get(0).has("stdout"));
        assertFalse(sub.get("submission").has("code"));

        JsonNode broken = call(HttpMethod.POST, "/api/student/coding/problems/" + problemId + "/submit", code("BROKEN", null), s, 200);
        assertEquals("COMPILE_ERROR", broken.get("submission").get("verdict").asText());
        assertTrue(broken.get("compileOutput").asText().contains("expected"));

        JsonNode ok = call(HttpMethod.POST, "/api/student/coding/problems/" + problemId + "/submit", code("CORRECT", null), s, 200);
        assertEquals("ACCEPTED", ok.get("submission").get("verdict").asText());
        JsonNode again = call(HttpMethod.GET, "/api/student/coding", null, s, 200);
        for (JsonNode x : again.get("problems")) if (x.get("id").asLong() == problemId) assertTrue(x.get("solved").asBoolean());

        Map<String, Object> bad = code("x", null);
        bad.put("language", "ruby");
        call(HttpMethod.POST, "/api/student/coding/problems/" + problemId + "/run", bad, s, 400);
    }

    @Test @Order(3)
    void throttleBlocksRapidRuns() throws Exception {
        Cookie s = student("23ME1001");
        call(HttpMethod.POST, "/api/student/coding/problems/" + problemId + "/run", code("CORRECT", null), s, 200);
        var req = request(HttpMethod.POST, "/api/student/coding/problems/" + problemId + "/run").header("X-Requested-With", "PlaceHub")
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(code("CORRECT", null))).cookie(s);
        mvc.perform(req).andExpect(status().is(429));
    }

    @Test @Order(4)
    void testOnlyProblemsAreHiddenFromPractice() throws Exception {
        Cookie s = student("23ME1001");
        JsonNode ov = call(HttpMethod.GET, "/api/student/coding", null, s, 200);
        assertFalse(ov.get("problems").findValuesAsText("title").contains("Climbing stairs"), "seeded test-only problem");
        assertTrue(ov.get("tests").size() >= 1, "seeded open test");
        long stairs = 0;
        for (JsonNode x : call(HttpMethod.GET, "/api/admin/coding/problems", null, staff(), 200).get("problems"))
            if (x.get("title").asText().equals("Climbing stairs")) stairs = x.get("id").asLong();
        call(HttpMethod.GET, "/api/student/coding/problems/" + stairs, null, s, 404);
    }

    @Test @Order(5)
    void timedTestScoresBestSubmissionAndEnforcesDeadline() throws Exception {
        Cookie a = staff();
        LocalDateTime now = LocalDateTime.now(ZoneId.of("Asia/Kolkata")).withNano(0);
        Map<String, Object> t = new LinkedHashMap<>();
        t.put("title", "Mech coding round");
        t.put("problemIds", List.of(problemId));
        t.put("durationMinutes", 30);
        t.put("opensAt", now.minusMinutes(5).toString());
        t.put("closesAt", now.plusMinutes(20).toString());   // closes before the 30 minutes are up
        t.put("departments", List.of("Mechanical Engineering"));
        t.put("published", true);
        testId = call(HttpMethod.POST, "/api/admin/coding/tests", t, a, 200).get("id").asLong();

        // Not for Computer Engineering
        Cookie other = student("23CE1002");
        call(HttpMethod.POST, "/api/student/coding/tests/" + testId + "/start", null, other, 404);

        Cookie s = student("23ME1001");
        JsonNode at = call(HttpMethod.POST, "/api/student/coding/tests/" + testId + "/start", null, s, 200);
        attemptId = at.get("attemptId").asLong();
        assertTrue(at.get("secondsLeft").asLong() <= 20 * 60, "deadline is capped at the closing time");
        assertEquals(attemptId, call(HttpMethod.POST, "/api/student/coding/tests/" + testId + "/start", null, s, 200).get("attemptId").asLong(), "starting again resumes");

        call(HttpMethod.POST, "/api/student/coding/problems/" + problemId + "/submit", code("HALF", attemptId), s, 200);
        JsonNode r = call(HttpMethod.POST, "/api/student/coding/problems/" + problemId + "/submit", code("WRONG", attemptId), s, 200);
        assertEquals(66, r.get("attempt").get("score").asInt(), "best of 2/3 and 0/3 → 66");

        // Someone else's attempt
        call(HttpMethod.GET, "/api/student/coding/attempts/" + attemptId, null, other, 404);

        // Time runs out
        var at2 = attempts.findById(attemptId).orElseThrow();
        at2.setDeadline(now.minusMinutes(1));
        attempts.save(at2);
        assertEquals("Time is up for this test. Your earlier submissions count.",
                call(HttpMethod.POST, "/api/student/coding/problems/" + problemId + "/submit", code("CORRECT", attemptId), s, 400).get("error").asText());

        JsonNode res = call(HttpMethod.GET, "/api/admin/coding/tests/" + testId + "/results", null, a, 200);
        assertEquals(1, res.get("rows").size());
        assertEquals(66, res.get("rows").get(0).get("score").asInt());
        assertEquals("23ME1001", res.get("rows").get(0).get("prn").asText());
    }

    @Test @Order(6)
    void badTestSettingsAreRejected() throws Exception {
        Cookie a = staff();
        LocalDateTime now = LocalDateTime.now();
        Map<String, Object> t = new LinkedHashMap<>();
        t.put("title", "x");
        t.put("problemIds", List.of(problemId));
        t.put("opensAt", now.toString());
        t.put("closesAt", now.minusHours(1).toString());
        call(HttpMethod.POST, "/api/admin/coding/tests", t, a, 400);
        t.put("closesAt", now.plusHours(1).toString());
        t.put("problemIds", List.of(999999));
        call(HttpMethod.POST, "/api/admin/coding/tests", t, a, 400);
    }
}
