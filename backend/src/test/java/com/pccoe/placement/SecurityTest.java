package com.pccoe.placement;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.pccoe.placement.security.GoogleTokenVerifier;
import com.pccoe.placement.security.Totp;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPublicKey;
import java.util.Date;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:sectest;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "app.storage.documents-dir=target/sectest-storage/docs",
        "app.storage.logos-dir=target/sectest-storage/logos",
        "app.auth.staff-mfa-required=true"
})
@AutoConfigureMockMvc
class SecurityTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;

    private MockHttpServletResponse call(String url, Object body, int expect, Cookie cookie) throws Exception {
        var req = post(url).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)).header("X-Requested-With", "PlaceHub");
        if (cookie != null) req.cookie(cookie);
        return mvc.perform(req).andExpect(status().is(expect)).andReturn().getResponse();
    }

    private JsonNode body(MockHttpServletResponse r) throws Exception {
        return json.readTree(r.getContentAsString());
    }

    @Test
    void totpMatchesRfc6238TestVector() {
        // RFC 6238 appendix B: secret "12345678901234567890", T=59s -> 94287082 (8 digits)
        String secret = com.pccoe.placement.security.TotpTestAccess.base32("12345678901234567890".getBytes());
        assertEquals("287082", Totp.code(secret, 59 / 30));
    }

    @Test
    void staffNeedTwoStepLoginAndCodesCannotBeReplayed() throws Exception {
        // Password alone does not log in: first login forces authenticator set-up
        JsonNode step = body(call("/api/auth/login", Map.of("username", "coord.comp", "password", "coord123"), 200, null));
        assertTrue(step.get("mfaSetupRequired").asBoolean());
        assertNull(step.get("user"));
        String secret = step.get("secret").asText();
        assertTrue(step.get("otpauthUri").asText().startsWith("otpauth://totp/"));

        call("/api/auth/mfa/setup-confirm", Map.of("mfaToken", step.get("mfaToken").asText(), "code", "000000"), 400, null);
        var done = call("/api/auth/mfa/setup-confirm", Map.of("mfaToken", step.get("mfaToken").asText(), "code", Totp.code(secret, Totp.currentStep())), 200, null);
        JsonNode d = body(done);
        assertEquals(10, d.get("recoveryCodes").size());
        String backup = d.get("recoveryCodes").get(0).asText();
        Cookie session = done.getCookie("PH_SESSION");
        assertNotNull(session);
        mvc.perform(get("/api/coordinator/students").cookie(session)).andExpect(status().isOk());

        // Next login: password then code; the code just used cannot be replayed
        JsonNode s2 = body(call("/api/auth/login", Map.of("username", "coord.comp", "password", "coord123"), 200, null));
        assertTrue(s2.get("mfaRequired").asBoolean());
        call("/api/auth/mfa/verify", Map.of("mfaToken", s2.get("mfaToken").asText(), "code", Totp.code(secret, Totp.currentStep())), 400, null);

        // Backup code works once
        var viaBackup = call("/api/auth/mfa/verify", Map.of("mfaToken", s2.get("mfaToken").asText(), "recoveryCode", backup), 200, null);
        assertEquals(9, body(viaBackup).get("recoveryCodesLeft").asInt());
        JsonNode s3 = body(call("/api/auth/login", Map.of("username", "coord.comp", "password", "coord123"), 200, null));
        call("/api/auth/mfa/verify", Map.of("mfaToken", s3.get("mfaToken").asText(), "recoveryCode", backup), 400, null);

        // A step token is not a login
        mvc.perform(get("/api/coordinator/students").header("Authorization", "Bearer " + s3.get("mfaToken").asText())).andExpect(status().isUnauthorized());
    }

    @Test
    void cookieSessionsNeedCsrfHeaderAndCanBeRevoked() throws Exception {
        var login = call("/api/auth/student-login", Map.of("prn", "23ME1001", "password", "student123"), 200, null);
        Cookie a = login.getCookie("PH_SESSION");
        Cookie b = call("/api/auth/student-login", Map.of("prn", "23ME1001", "password", "student123"), 200, null).getCookie("PH_SESSION");

        // State-changing request without the header is refused (CSRF protection)
        mvc.perform(post("/api/student/notifications/read-all").cookie(a)).andExpect(status().isForbidden());
        mvc.perform(post("/api/student/notifications/read-all").cookie(a).header("X-Requested-With", "PlaceHub")).andExpect(status().isOk());

        // Two devices; log out the other one from the first
        String list = mvc.perform(get("/api/auth/sessions").cookie(a)).andReturn().getResponse().getContentAsString();
        assertTrue(json.readTree(list).size() >= 2);
        call("/api/auth/sessions/revoke-others", Map.of(), 200, a);
        mvc.perform(get("/api/student/dashboard").cookie(b)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/student/dashboard").cookie(a)).andExpect(status().isOk());

        // Logout ends the session server-side, even if the old cookie is replayed
        var out = call("/api/auth/logout", Map.of(), 200, a);
        assertEquals(0, out.getCookie("PH_SESSION").getMaxAge());
        mvc.perform(get("/api/student/dashboard").cookie(a)).andExpect(status().isUnauthorized());
    }

    @Test
    void accountLocksAfterRepeatedFailures() throws Exception {
        for (int i = 0; i < 5; i++) call("/api/auth/login", Map.of("username", "admin", "password", "wrong" + i), 401, null);
        // Even the right password is refused while locked
        call("/api/auth/login", Map.of("username", "admin", "password", "admin123"), 429, null);
    }

    @Test
    void securityHeadersOnApi() throws Exception {
        var r = mvc.perform(get("/api/public/meta")).andReturn().getResponse();
        assertEquals("default-src 'none'; frame-ancestors 'none'", r.getHeader("Content-Security-Policy"));
        assertEquals("nosniff", r.getHeader("X-Content-Type-Options"));
        assertEquals("no-referrer", r.getHeader("Referrer-Policy"));
    }

    @Test
    void googleTokensOnlyFromCollegeWorkspace() throws Exception {
        KeyPairGenerator g = KeyPairGenerator.getInstance("RSA");
        g.initialize(2048);
        KeyPair kp = g.generateKeyPair();
        var verifier = new GoogleTokenVerifier("client-123.apps.googleusercontent.com", List.of("pccoepune.org"),
                NimbusJwtDecoder.withPublicKey((RSAPublicKey) kp.getPublic()).build());
        java.util.function.BiFunction<Map<String, Object>, String, String> token = (claims, aud) -> {
            try {
                JWTClaimsSet.Builder c = new JWTClaimsSet.Builder().issuer("https://accounts.google.com").subject("1234")
                        .audience(aud).expirationTime(new Date(System.currentTimeMillis() + 600_000)).issueTime(new Date());
                claims.forEach(c::claim);
                SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.RS256), c.build());
                jwt.sign(new RSASSASigner(kp.getPrivate()));
                return jwt.serialize();
            } catch (Exception e) { throw new RuntimeException(e); }
        };
        String aud = "client-123.apps.googleusercontent.com";
        var ok = verifier.verify(token.apply(Map.of("email", "aniket.c25@pccoepune.org", "email_verified", true, "hd", "pccoepune.org"), aud));
        assertEquals("aniket.c25@pccoepune.org", ok.email());
        // personal Gmail account
        assertThrows(ResponseStatusException.class, () -> verifier.verify(token.apply(Map.of("email", "someone@gmail.com", "email_verified", true), aud)));
        // token issued for another app
        assertThrows(ResponseStatusException.class, () -> verifier.verify(token.apply(Map.of("email", "a@pccoepune.org", "email_verified", true, "hd", "pccoepune.org"), "other-app")));
        // unverified email
        assertThrows(ResponseStatusException.class, () -> verifier.verify(token.apply(Map.of("email", "a@pccoepune.org", "email_verified", false, "hd", "pccoepune.org"), aud)));
    }
}
