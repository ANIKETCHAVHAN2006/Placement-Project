package com.pccoe.placement;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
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

/** Step 10a/b: college-limited admins only see their college; group-only settings; NIRF/NAAC reports; staff accounts. */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:colltest;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "app.storage.documents-dir=target/colltest-storage/docs",
        "app.storage.logos-dir=target/colltest-storage/logos",
        "app.auth.staff-mfa-required=false",
        "app.email-import.enabled=false"
})
@AutoConfigureMockMvc
class MultiCollegeTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;

    private Cookie login(String u, String p) throws Exception {
        return Objects.requireNonNull(mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("username", u, "password", p)))).andReturn().getResponse().getCookie("PH_SESSION"));
    }

    private JsonNode call(HttpMethod m, String url, Object body, Cookie c, int expect) throws Exception {
        String r = mvc.perform(request(m, url).cookie(c).header("X-Requested-With", "PlaceHub").contentType(MediaType.APPLICATION_JSON)
                .content(body == null ? "" : json.writeValueAsString(body))).andExpect(status().is(expect)).andReturn().getResponse().getContentAsString();
        return r.isBlank() ? null : json.readTree(r);
    }

    @Test
    void collegeAdminSeesOnlyTheirCollege() throws Exception {
        Cookie group = login("admin", "admin123");
        Cookie pccoer = login("pccoer.admin", "admin123");

        JsonNode all = call(HttpMethod.GET, "/api/admin/students", null, group, 200);
        JsonNode mine = call(HttpMethod.GET, "/api/admin/students", null, pccoer, 200);
        assertTrue(mine.size() > 0 && mine.size() < all.size());
        mine.forEach(n -> assertEquals("PCCOE&R", n.get("student").get("college").asText()));

        long otherId = -1;
        for (JsonNode n : all) if (!n.get("student").get("college").asText().equals("PCCOE&R")) { otherId = n.get("student").get("id").asLong(); break; }
        call(HttpMethod.GET, "/api/admin/students/" + otherId, null, pccoer, 404);
        call(HttpMethod.GET, "/api/admin/students/" + otherId, null, group, 200);

        call(HttpMethod.GET, "/api/admin/placements", null, pccoer, 200).forEach(p -> assertEquals("PCCOE&R", p.get("college").asText()));
        call(HttpMethod.PUT, "/api/admin/policy", Map.of("enabled", true, "dreamMinLpa", 8, "superDreamMinLpa", 15, "maxAcceptedOffers", 2,
                "declinedCountsAsPlaced", true, "internshipsExempt", true, "offerResponseDays", 3, "noShowLimit", 2, "noShowDebarDays", 30), pccoer, 403);
        call(HttpMethod.GET, "/api/admin/staff", null, pccoer, 403);
        call(HttpMethod.GET, "/api/admin/reports/colleges?batch=2026", null, pccoer, 403);

        // Reports
        JsonNode nirf = call(HttpMethod.GET, "/api/admin/reports/nirf?batch=2026", null, group, 200);
        assertTrue(nirf.get("rows").size() > 1);
        JsonNode total = nirf.get("total");
        assertTrue(total.get("placed").asInt() > 0);
        assertTrue(total.get("medianSalaryRupees").asLong() > 100000, "median salary in rupees");
        JsonNode nirfMine = call(HttpMethod.GET, "/api/admin/reports/nirf?batch=2026&college=PCCOE", null, pccoer, 200);
        assertEquals("PCCOE&R", nirfMine.get("college").asText(), "college admins can't ask for another college");
        JsonNode naac = call(HttpMethod.GET, "/api/admin/reports/naac?batch=2026", null, group, 200);
        assertTrue(naac.get("placed").size() > 0);
        assertNotNull(naac.get("placed").get(0).get("employer"));
        assertTrue(call(HttpMethod.GET, "/api/admin/reports/colleges?batch=2026", null, group, 200).size() > 1);

        // Staff accounts
        call(HttpMethod.POST, "/api/admin/staff", Map.of("username", "nmiet.tpo", "role", "ADMIN", "college", "NMIET", "password", "short"), group, 400);
        JsonNode created = call(HttpMethod.POST, "/api/admin/staff", Map.of("username", "nmiet.tpo", "displayName", "NMIET TPO", "role", "ADMIN", "college", "NMIET", "password", "Placement2026x"), group, 200);
        Cookie nmiet = login("nmiet.tpo", "Placement2026x");
        call(HttpMethod.GET, "/api/admin/students", null, nmiet, 200).forEach(n -> assertEquals("NMIET", n.get("student").get("college").asText()));
        call(HttpMethod.POST, "/api/admin/staff/" + created.get("id").asLong() + "/active", Map.of("active", false), group, 200);
        call(HttpMethod.GET, "/api/admin/students", null, nmiet, 401);
    }
}
