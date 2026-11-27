package com.pccoe.placement.config;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.Profiles;

import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

/**
 * Runs before anything else starts (an EnvironmentPostProcessor, registered in META-INF/spring.factories) and only
 * when the "prod" profile is active. Stops the server from starting with the development secrets or settings, so
 * a misconfigured .env fails with a clear list of what to fix instead of running insecurely.
 */
public class ProductionGuard implements EnvironmentPostProcessor {
    static final String DEV_JWT = "change-me-placehub-dev-secret-key-0123456789abcdef";
    static final String DEV_STORAGE_KEY = "cGxhY2VodWItZGV2LWtleS0zMmJ5dGVzLWxvbmctISE=";

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment env, SpringApplication app) {
        if (!env.acceptsProfiles(Profiles.of("prod"))) return;
        // A public demo site (profile "demo", fictional data and shared logins) needs no ERP and no mail server;
        // every other production check still applies.
        boolean demo = env.acceptsProfiles(Profiles.of("demo"));
        List<String> problems = check(env.getProperty("app.jwt.secret"), env.getProperty("app.storage.encryption-key"),
                env.getProperty("app.public-url"), demo ? "demo" : env.getProperty("spring.mail.host", ""),
                env.getProperty("spring.datasource.url"), env.getProperty("spring.datasource.password", ""));
        if (!demo) problems.addAll(checkErp(env.getProperty("app.erp.mode", "mock"), env.getProperty("app.erp.http.base-url", "")));
        if (!problems.isEmpty()) {
            String msg = "Refusing to start in production. Fix these in deploy/.env:\n - " + String.join("\n - ", problems);
            System.err.println("\n" + msg + "\n");
            throw new IllegalStateException(msg);
        }
    }

    static List<String> checkErp(String mode, String baseUrl) {
        List<String> p = new ArrayList<>();
        if (!"http".equals(mode))
            p.add("APP_ERP_MODE must be http: the demo ERP lets any imported student in with the shared demo password");
        else if (baseUrl == null || !baseUrl.startsWith("https://") || baseUrl.contains("example-college"))
            p.add("APP_ERP_BASE_URL must be the college ERP's https:// API address");
        return p;
    }

    static List<String> check(String jwt, String storageKey, String publicUrl, String mailHost, String dbUrl, String dbPassword) {
        List<String> p = new ArrayList<>();
        if (jwt == null || jwt.length() < 32 || jwt.equals(DEV_JWT))
            p.add("APP_JWT_SECRET must be a new random value of at least 32 characters");
        if (storageKey == null || storageKey.equals(DEV_STORAGE_KEY)) {
            p.add("APP_STORAGE_KEY must be a new random 256-bit key (base64)");
        } else {
            try {
                if (Base64.getDecoder().decode(storageKey).length != 32) p.add("APP_STORAGE_KEY must decode to exactly 32 bytes");
            } catch (IllegalArgumentException e) {
                p.add("APP_STORAGE_KEY is not valid base64");
            }
        }
        if (publicUrl == null || !publicUrl.startsWith("https://"))
            p.add("DOMAIN must be set (the portal address becomes https://DOMAIN)");
        if (mailHost == null || mailHost.isBlank())
            p.add("SMTP_HOST is required (students receive login codes by email)");
        if (dbUrl == null || dbUrl.startsWith("jdbc:h2"))
            p.add("Production must use MySQL (SPRING_PROFILES_ACTIVE=mysql,prod)");
        if (dbPassword == null || dbPassword.length() < 12 || dbPassword.equals("root"))
            p.add("DB_PASSWORD must be at least 12 characters");
        return p;
    }
}
