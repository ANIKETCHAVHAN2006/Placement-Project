package com.pccoe.placement;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** The single-container demo (profiles demo + render): serves the web app, no authenticator for staff, risky actions off. */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:demosite;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "app.frontend-dir=target/demosite-web",
        "app.email-import.enabled=false"
})
@ActiveProfiles({"demo", "render"})
@AutoConfigureMockMvc
class DemoSiteTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;

    @BeforeAll
    static void web() throws Exception {
        Path d = Path.of("target/demosite-web/assets");
        Files.createDirectories(d);
        Files.writeString(Path.of("target/demosite-web/index.html"), "<!DOCTYPE html><title>PlaceHub</title>");
        Files.writeString(d.resolve("app-123.js"), "console.log(1)");
    }

    @Test
    void demoSite() throws Exception {
        // The web app, with app routes falling back to index.html and the page security policy
        mvc.perform(get("/")).andExpect(status().isOk()).andExpect(forwardedUrl("/index.html"))
                .andExpect(header().string("Content-Security-Policy", org.hamcrest.Matchers.startsWith("default-src 'self'")));
        mvc.perform(get("/index.html")).andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.containsString("PlaceHub")));
        mvc.perform(get("/admin/feedback")).andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.containsString("PlaceHub")));
        mvc.perform(get("/assets/app-123.js")).andExpect(status().isOk()).andExpect(header().string("Cache-Control", org.hamcrest.Matchers.containsString("immutable")));
        // ...but unknown API addresses are not turned into the page
        String r = mvc.perform(get("/api/public/nothing-here")).andReturn().getResponse().getContentAsString();
        assertFalse(r.contains("<title>PlaceHub"));
        mvc.perform(get("/api/admin/feedback")).andExpect(status().isUnauthorized());

        mvc.perform(get("/api/public/meta")).andExpect(jsonPath("$.demo").value(true));

        // Demo admin logs in straight away (no authenticator app), but can't change the shared password
        var res = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("username", "admin", "password", "admin123")))).andExpect(status().isOk()).andReturn().getResponse();
        Cookie c = res.getCookie("PH_SESSION");
        assertNotNull(c, res.getContentAsString());
        mvc.perform(post("/api/auth/change-password").cookie(c).header("X-Requested-With", "PlaceHub").contentType(MediaType.APPLICATION_JSON)
                .content("{\"currentPassword\":\"admin123\",\"newPassword\":\"Hijacked12345\"}")).andExpect(status().isForbidden());
        mvc.perform(post("/api/admin/staff/1/active").cookie(c).header("X-Requested-With", "PlaceHub").contentType(MediaType.APPLICATION_JSON)
                .content("{\"active\":false}")).andExpect(status().isForbidden());
        // ordinary admin work still works
        mvc.perform(get("/api/admin/feedback").cookie(c)).andExpect(status().isOk());
    }
}
