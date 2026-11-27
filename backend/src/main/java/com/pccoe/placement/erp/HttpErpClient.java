package com.pccoe.placement.erp;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.Map;
import java.util.Optional;

/**
 * Real ERP connector (placeholder mapping). Expected contract - adapt to your ERP vendor:
 * <pre>
 * POST {base-url}{login-path}   body: {"prn": "...", "password": "..."}
 *   200 -> ErpStudentProfile JSON, 401 -> invalid credentials
 * GET  {base-url}{profile-path} (header X-API-Key) -> ErpStudentProfile JSON
 * </pre>
 */
@Component
@ConditionalOnProperty(name = "app.erp.mode", havingValue = "http")
public class HttpErpClient implements ErpClient {
    private static final Logger log = LoggerFactory.getLogger(HttpErpClient.class);

    private final RestClient client;
    private final String loginPath;
    private final String profilePath;

    public HttpErpClient(@Value("${app.erp.http.base-url}") String baseUrl,
                         @Value("${app.erp.http.login-path}") String loginPath,
                         @Value("${app.erp.http.profile-path}") String profilePath,
                         @Value("${app.erp.http.api-key}") String apiKey) {
        var factory = new org.springframework.http.client.SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(5_000);   // a slow or hung ERP must not tie up the portal
        factory.setReadTimeout(10_000);
        this.client = RestClient.builder()
                .requestFactory(factory)
                .baseUrl(baseUrl)
                .defaultHeader("X-API-Key", apiKey)
                .build();
        this.loginPath = loginPath;
        this.profilePath = profilePath;
    }

    @Override
    public Optional<ErpStudentProfile> authenticate(String prn, String password) {
        try {
            ErpStudentProfile p = client.post().uri(loginPath)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("prn", prn, "password", password))
                    .retrieve()
                    .body(ErpStudentProfile.class);
            return Optional.ofNullable(p);
        } catch (org.springframework.web.client.HttpClientErrorException e) {
            // 4xx from the ERP: wrong PRN or password.
            log.info("ERP rejected login for {}: {}", prn, e.getStatusCode());
            return Optional.empty();
        } catch (RestClientException e) {
            // ERP down, unreachable, timing out or failing (5xx). Not the student's fault: do not count it
            // as a failed attempt, and say what is going on.
            log.warn("ERP unavailable during login for {}: {}", prn, e.getMessage());
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE,
                    "The college ERP is not responding right now, so we can't check your password. "
                            + "Please try again in a few minutes, or use \"Sign in with Google\" if you have used it before.");
        }
    }

    @Override
    public Optional<ErpStudentProfile> fetchProfile(String prn) {
        try {
            return Optional.ofNullable(client.get().uri(profilePath, prn).retrieve().body(ErpStudentProfile.class));
        } catch (RestClientException e) {
            log.warn("ERP profile fetch failed for {}: {}", prn, e.getMessage());
            return Optional.empty();
        }
    }
}
