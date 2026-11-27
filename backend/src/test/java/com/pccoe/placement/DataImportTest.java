package com.pccoe.placement;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pccoe.placement.model.Enums;
import com.pccoe.placement.repo.StudentRepository;
import com.pccoe.placement.util.Branches;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Change 3: Excel import of the student list and past placements, the public record it feeds, and undo. */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:importtest;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "app.storage.documents-dir=target/importtest-storage/docs",
        "app.storage.logos-dir=target/importtest-storage/logos",
        "app.auth.staff-mfa-required=false",
        "app.email-import.enabled=false"
})
@AutoConfigureMockMvc
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class DataImportTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired StudentRepository students;

    private Cookie login(String u, String p) throws Exception {
        return Objects.requireNonNull(mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("username", u, "password", p)))).andReturn().getResponse().getCookie("PH_SESSION"));
    }

    private JsonNode call(HttpMethod m, String url, Object body, Cookie c, int expect) throws Exception {
        var req = request(m, url).header("X-Requested-With", "PlaceHub").contentType(MediaType.APPLICATION_JSON)
                .content(body == null ? "" : json.writeValueAsString(body));
        if (c != null) req.cookie(c);
        String r = mvc.perform(req).andExpect(status().is(expect)).andReturn().getResponse().getContentAsString();
        return r.isBlank() ? null : json.readTree(r);
    }

    private static Map<String, String> row(String... kv) {
        Map<String, String> m = new LinkedHashMap<>();
        for (int i = 0; i < kv.length; i += 2) m.put(kv[i], kv[i + 1]);
        return m;
    }

    private static Map<String, Object> req(String file, List<Map<String, String>> rows, boolean dry) {
        return Map.of("fileName", file, "rows", rows, "dryRun", dry);
    }

    // Spreadsheet headings as people really write them.
    private static final List<Map<String, String>> ROSTER = List.of(
            row("Sr. No.", "1", "PRN No.", "19CE3001", "Student Name", "Asha Kale", "Branch", "Comp", "Batch", "2019-2023", "CGPA", "8.4", "Remarks", "Good communication"),
            row("Sr. No.", "2", "PRN No.", "19CE3002", "Student Name", "Ravi Joshi", "Branch", "Computer Engg.", "Batch", "2019-23", "CGPA", "7.1", "Remarks", ""),
            row("Sr. No.", "2b", "PRN No.", "19IT3009", "Student Name", "Mira Shah", "Branch", "IT", "Batch", "2023", "CGPA", "8.1", "Remarks", "Not interested - family business"),
            row("Sr. No.", "3", "PRN No.", "19ME3003", "Student Name", "Neha Patil", "Branch", "MECH", "Batch", "2023", "CGPA", "7.9", "Remarks", ""),
            row("Sr. No.", "4", "PRN No.", "19ME3004", "Student Name", "Omkar Pawar", "Branch", "Mechanical", "Batch", "2023", "CGPA", "6.8", "Remarks", "", "Status", "Higher studies (MS)"),
            row("Sr. No.", "5", "PRN No.", "", "Student Name", "No Prn", "Branch", "IT", "Batch", "2023", "CGPA", "7", "Remarks", ""),
            row("Sr. No.", "6", "PRN No.", "19IT3006", "Student Name", "Bad Cgpa", "Branch", "IT", "Batch", "2023", "CGPA", "78", "Remarks", ""),
            row("Sr. No.", "7", "PRN No.", "19CE3001", "Student Name", "Asha Again", "Branch", "Comp", "Batch", "2023", "CGPA", "8.4", "Remarks", ""),
            row("Sr. No.", "8", "PRN No.", "19IT3008", "Student Name", "No Branch", "Branch", "", "Batch", "2023", "CGPA", "7.2", "Remarks", ""));

    @Test @Order(1)
    void parsing() {
        assertEquals("Computer Engineering", Branches.canonical("Comp").orElseThrow());
        assertEquals("Electronics & Telecommunication", Branches.canonical("E&TC").orElseThrow());
        assertEquals("Artificial Intelligence & Data Science", Branches.canonical("AI & DS").orElseThrow());
        assertTrue(Branches.canonical("Chemical").isEmpty());
    }

    @Test @Order(2)
    void studentListCheckThenImport() throws Exception {
        Cookie admin = login("admin", "admin123");
        long before = students.count();
        // A seeded student (not ERP-linked in the demo) gets a status change in the same file: the check must not save it.
        var existing = students.findAll().stream().filter(s -> s.getPassoutYear() == 2027 && s.getPlacementStatus() == Enums.PlacementStatus.NOT_PLACED).findFirst().orElseThrow();
        List<Map<String, String>> rows = new ArrayList<>(ROSTER);
        rows.add(row("Sr. No.", "9", "PRN No.", existing.getPrn(), "Student Name", existing.getName(), "Branch", existing.getDepartment(), "Batch", "2027", "CGPA", String.valueOf(existing.getCgpa()), "Remarks", "", "Status", "Opted out"));

        JsonNode check = call(HttpMethod.POST, "/api/admin/data-import/students", req("roster.xlsx", rows, true), admin, 200);
        assertEquals(5, check.get("created").asInt(), check.toString());
        assertEquals(1, check.get("updated").asInt());
        assertEquals(4, check.get("errorCount").asInt(), check.get("errors").toString());
        String errs = check.get("errors").toString();
        assertTrue(errs.contains("PRN is missing") && errs.contains("CGPA must be") && errs.contains("appears twice") && errs.contains("branch missing"), errs);
        assertEquals("Branch", check.get("mapping").get("department").asText());
        assertFalse(check.get("unknownColumns").toString().contains("Remarks"), "Remarks is read for Higher studies / Not interested");
        assertFalse(check.get("warnings").toString().contains("not understood"), "other remarks are ignored quietly");
        assertEquals(before, students.count(), "a check adds nothing");
        assertEquals(Enums.PlacementStatus.NOT_PLACED, students.findById(existing.getId()).orElseThrow().getPlacementStatus(), "a check changes nothing");

        JsonNode done = call(HttpMethod.POST, "/api/admin/data-import/students", req("roster.xlsx", rows, false), admin, 200);
        assertEquals(5, done.get("created").asInt());
        assertTrue(done.has("importId"));
        assertEquals(before + 5, students.count());
        assertEquals(Enums.PlacementStatus.OPTED_OUT, students.findByPrnIgnoreCase("19IT3009").orElseThrow().getPlacementStatus());
        var asha = students.findByPrnIgnoreCase("19CE3001").orElseThrow();
        assertEquals("Computer Engineering", asha.getDepartment());
        assertEquals(2023, asha.getPassoutYear());
        assertEquals(Enums.PlacementStatus.HIGHER_STUDIES, students.findByPrnIgnoreCase("19ME3004").orElseThrow().getPlacementStatus());
        assertEquals(Enums.PlacementStatus.OPTED_OUT, students.findById(existing.getId()).orElseThrow().getPlacementStatus());

        JsonNode again = call(HttpMethod.POST, "/api/admin/data-import/students", req("roster.xlsx", rows, true), admin, 200);
        assertEquals(0, again.get("created").asInt());
        assertEquals(6, again.get("unchanged").asInt(), "importing the same file twice changes nothing");
    }

    @Test @Order(3)
    void pastPlacementsFeedThePublicRecordAndCanBeUndone() throws Exception {
        Cookie admin = login("admin", "admin123");
        List<Map<String, String>> rows = List.of(
                row("PRN", "19CE3001", "Name", "", "Company", "Infosys", "Designation", "Systems Engineer", "CTC", "₹5,50,000", "Year of Passing", "2023"),
                row("PRN", "19CE3002", "Name", "", "Company", "Tata Consultancy Services", "Designation", "Ninja", "CTC", "3.6 LPA", "Year of Passing", ""),
                row("PRN", "19CE3002", "Name", "", "Company", "Zentrix Labs", "Designation", "SDE", "CTC", "12", "Year of Passing", "2023"),
                row("PRN", "", "Name", "Old Alumnus", "Company", "Zentrix Labs", "Designation", "SDE", "CTC", "11", "Year of Passing", "2023", "Branch", "E&TC"),
                row("PRN", "19ME3003", "Name", "", "Company", "Infosys", "Designation", "Systems Engineer", "CTC", "abc", "Year of Passing", "2023"),
                row("PRN", "19CE3001", "Name", "", "Company", "Infosys", "Designation", "Systems Engineer", "CTC", "5.5", "Year of Passing", "2023"));
        JsonNode check = call(HttpMethod.POST, "/api/admin/data-import/placements", req("history.xlsx", rows, true), admin, 200);
        assertEquals(4, check.get("created").asInt(), check.toString());
        assertEquals(1, check.get("errorCount").asInt());
        assertEquals(1, check.get("unchanged").asInt(), "the repeated Infosys row is recognised as the same record");
        assertTrue(check.get("newCompanies").toString().contains("Zentrix Labs"));

        JsonNode done = call(HttpMethod.POST, "/api/admin/data-import/placements", req("history.xlsx", rows, false), admin, 200);
        long importId = done.get("importId").asLong();

        JsonNode rec = call(HttpMethod.GET, "/api/public/site/record?batch=2023", null, null, 200).get("summary");
        // Roster for 2023: 3 job-seekers (Omkar chose higher studies). Asha + Ravi placed from the roster, Old Alumnus by name.
        assertEquals(3, rec.get("students").asInt(), rec.toString());
        assertEquals(3, rec.get("placed").asInt());
        assertEquals(100.0, rec.get("placementPercent").asDouble(), "capped at 100% even with an off-roster alumnus");
        assertEquals(12.0, rec.get("highestLpa").asDouble());
        assertEquals(Enums.PlacementStatus.PLACED, students.findByPrnIgnoreCase("19CE3002").orElseThrow().getPlacementStatus());

        JsonNode undo = call(HttpMethod.POST, "/api/admin/data-import/" + importId + "/undo", null, admin, 200);
        assertEquals(4, undo.get("removed").asInt());
        JsonNode after = call(HttpMethod.GET, "/api/public/site/record?batch=2023", null, null, 200).get("summary");
        assertEquals(0, after.get("placed").asInt());
        assertEquals(Enums.PlacementStatus.NOT_PLACED, students.findByPrnIgnoreCase("19CE3002").orElseThrow().getPlacementStatus());
        call(HttpMethod.POST, "/api/admin/data-import/" + importId + "/undo", null, admin, 400);
    }

    @Test @Order(4)
    void collegeAdminImportsOnlyForTheirCollegeAndUndoStudents() throws Exception {
        Cookie pccoer = login("pccoer.admin", "admin123");
        JsonNode r = call(HttpMethod.POST, "/api/admin/data-import/students", req("pccoer.csv", List.of(
                row("PRN", "19CV3101", "Name", "Kiran Mane", "Branch", "Civil", "Passout Year", "2023", "College", "PCCOE"),
                row("PRN", "19CV3102", "Name", "Sana Shaikh", "Branch", "Civil", "Passout Year", "2023")), false), pccoer, 200);
        assertEquals(1, r.get("created").asInt());
        assertTrue(r.get("errors").toString().contains("not yours"));
        assertEquals("PCCOE&R", students.findByPrnIgnoreCase("19CV3102").orElseThrow().getCollege());

        JsonNode hist = call(HttpMethod.GET, "/api/admin/data-import/history", null, pccoer, 200);
        assertEquals(1, hist.size(), "a college admin sees only their own imports");
        JsonNode undo = call(HttpMethod.POST, "/api/admin/data-import/" + hist.get(0).get("id").asLong() + "/undo", null, pccoer, 200);
        assertEquals(1, undo.get("removed").asInt());
        assertTrue(students.findByPrnIgnoreCase("19CV3102").isEmpty());

        Cookie admin = login("admin", "admin123");
        long groupImport = call(HttpMethod.GET, "/api/admin/data-import/history", null, admin, 200).findValues("id").stream()
                .map(JsonNode::asLong).filter(id -> id != hist.get(0).get("id").asLong()).findFirst().orElseThrow();
        call(HttpMethod.POST, "/api/admin/data-import/" + groupImport + "/undo", null, pccoer, 404);
    }
}
