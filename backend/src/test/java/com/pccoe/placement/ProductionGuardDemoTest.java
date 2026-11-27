package com.pccoe.placement;

import com.pccoe.placement.config.ProductionGuard;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.mock.env.MockEnvironment;

import static org.junit.jupiter.api.Assertions.*;

/** The production check accepts a demo site without ERP or mail server, but still demands real secrets and HTTPS. */
class ProductionGuardDemoTest {
    private MockEnvironment env(String... profiles) {
        MockEnvironment e = new MockEnvironment();
        e.setActiveProfiles(profiles);
        e.setProperty("app.jwt.secret", "a-real-random-secret-0123456789abcdefghijkl");
        e.setProperty("app.storage.encryption-key", java.util.Base64.getEncoder().encodeToString(new byte[32]).replace('A', 'B'));
        e.setProperty("app.public-url", "https://demo.example.org");
        e.setProperty("spring.datasource.url", "jdbc:mysql://db/placehub");
        e.setProperty("spring.datasource.password", "a-long-db-password");
        e.setProperty("app.erp.mode", "mock");
        return e;
    }

    @Test
    void demoNeedsNoErpOrMail() {
        assertDoesNotThrow(() -> new ProductionGuard().postProcessEnvironment(env("prod", "demo"), new SpringApplication()));
        IllegalStateException ex = assertThrows(IllegalStateException.class, () -> new ProductionGuard().postProcessEnvironment(env("prod"), new SpringApplication()));
        assertTrue(ex.getMessage().contains("APP_ERP_MODE") && ex.getMessage().contains("SMTP_HOST"));
        MockEnvironment weak = env("prod", "demo");
        weak.setProperty("app.public-url", "http://demo.example.org");
        assertThrows(IllegalStateException.class, () -> new ProductionGuard().postProcessEnvironment(weak, new SpringApplication()), "still needs https");
    }
}
