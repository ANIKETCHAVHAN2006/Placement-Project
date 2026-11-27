package com.pccoe.placement.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

/**
 * Talks to the separate code runner service (runner/ in the project, "runner" in docker-compose). The backend never
 * runs student code itself. Not configured = coding practice shows "not set up yet".
 */
@Component
public class CodeRunnerClient {
    private final String url;
    private final String token;
    private final RestClient client;
    private static final ObjectMapper JSON = new ObjectMapper();

    public CodeRunnerClient(@Value("${app.coding.runner-url:}") String url, @Value("${app.coding.runner-token:}") String token) {
        this.url = url == null ? "" : url.replaceAll("/+$", "");
        this.token = token;
        var f = new SimpleClientHttpRequestFactory();
        f.setConnectTimeout(3_000);
        f.setReadTimeout(180_000);
        this.client = RestClient.builder().requestFactory(f).build();
    }

    public boolean configured() { return !url.isBlank() && token != null && !token.isBlank(); }

    @SuppressWarnings("unchecked")
    public Map<String, Object> run(String language, String code, List<Map<String, String>> tests, int timeLimitMs) {
        if (!configured()) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Coding practice isn't set up on this server yet.");
        try {
            // Sent with a Content-Length (not chunked): the runner's small HTTP server reads exactly that many bytes.
            byte[] body = JSON.writeValueAsBytes(Map.of("language", language, "code", code, "tests", tests, "timeLimitMs", timeLimitMs));
            return client.post().uri(url + "/run").contentType(MediaType.APPLICATION_JSON).contentLength(body.length)
                    .header("X-Runner-Token", token).body(body).retrieve().body(Map.class);
        } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
            throw new IllegalStateException(e);
        } catch (HttpStatusCodeException e) {
            String msg = "The code runner refused the request";
            try { msg = String.valueOf(JSON.readValue(e.getResponseBodyAsString(), Map.class).getOrDefault("error", msg)); } catch (Exception ignored) {}
            throw new ResponseStatusException(e.getStatusCode().value() == 503 ? HttpStatus.SERVICE_UNAVAILABLE : HttpStatus.BAD_REQUEST, msg);
        } catch (RestClientException e) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "The code runner isn't responding. Try again in a minute.");
        }
    }
}
