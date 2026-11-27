package com.pccoe.placement.web;

import com.pccoe.placement.service.SettingsService;
import com.pccoe.placement.service.StorageService;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.MediaTypeFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.*;

/** Unauthenticated endpoints: landing-page meta and company/college logos. */
@RestController
@RequestMapping("/api/public")
public class PublicController {
    public static final List<String> DEPARTMENTS = List.of(
            "Computer Engineering", "Information Technology", "Electronics & Telecommunication",
            "Mechanical Engineering", "Civil Engineering", "Electrical Engineering",
            "Artificial Intelligence & Data Science", "Automobile Engineering", "Production Engineering");
    public static final List<String> COLLEGES = List.of("PCCOE", "PCCOE&R", "NMIET", "NCER", "PCU");
    public static final List<String> COURSES = List.of("B.E./B.Tech", "M.E./M.Tech", "MCA");

    private final SettingsService settings;
    private final StorageService storage;
    @org.springframework.beans.factory.annotation.Autowired
    private com.pccoe.placement.security.GoogleTokenVerifier google;
    @org.springframework.beans.factory.annotation.Value("${app.auth.allowed-email-domains}")
    private String emailDomains;

    @org.springframework.beans.factory.annotation.Autowired
    private com.pccoe.placement.service.PolicyService policy;
    @org.springframework.beans.factory.annotation.Autowired
    private com.pccoe.placement.notify.PushService push;
    @org.springframework.beans.factory.annotation.Value("${app.demo-mode:false}")
    private boolean demoMode;
    @org.springframework.beans.factory.annotation.Value("${app.digilocker.enabled:false}")
    private boolean digilockerEnabled;

    public PublicController(SettingsService settings, StorageService storage) {
        this.settings = settings;
        this.storage = storage;
    }

    @GetMapping("/meta")
    public Map<String, Object> meta() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("departments", DEPARTMENTS);
        m.put("colleges", COLLEGES);
        m.put("courses", COURSES);
        m.put("settings", settings.publicSettings());
        m.put("pushPublicKey", push.publicKey());
        m.put("digilockerEnabled", digilockerEnabled);
        var pol = policy.get();
        m.put("policy", Map.of("enabled", pol.enabled(), "dreamMinLpa", pol.dreamMinLpa(), "superDreamMinLpa", pol.superDreamMinLpa()));
        m.put("googleClientId", google.enabled() ? google.clientId() : null);
        m.put("demo", demoMode);
        m.put("emailDomains", Arrays.stream(emailDomains.split(",")).map(String::trim).filter(d -> !d.isEmpty()).toList());
        return m;
    }

    @GetMapping("/logos/{name:.+}")
    public ResponseEntity<Resource> logo(@PathVariable String name) {
        Path p = storage.logoPath(name);
        if (!Files.exists(p)) return ResponseEntity.notFound().build();
        MediaType type = MediaTypeFactory.getMediaType(name).orElse(MediaType.APPLICATION_OCTET_STREAM);
        return ResponseEntity.ok().contentType(type)
                .cacheControl(CacheControl.maxAge(Duration.ofDays(7)))
                .header("X-Content-Type-Options", "nosniff")
                .header("Content-Security-Policy", "default-src 'none'; style-src 'unsafe-inline'")
                .body(new FileSystemResource(p));
    }
}
