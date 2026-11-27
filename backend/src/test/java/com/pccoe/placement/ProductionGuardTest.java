package com.pccoe.placement;

import com.pccoe.placement.config.ProductionGuardAccess;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ProductionGuardTest {
    private static final String GOOD_KEY = "q83vEjRWeJq83vEjRWeJq83vEjRWeJq83vEjRWeJq80="; // 32 bytes

    @Test
    void acceptsAProperConfiguration() {
        assertTrue(ProductionGuardAccess.check("x".repeat(48), GOOD_KEY, "https://placements.pccoepune.org",
                "smtp.gmail.com", "jdbc:mysql://db:3306/placehub", "a-long-db-password").isEmpty());
    }

    @Test
    void rejectsDevelopmentDefaults() {
        var p = ProductionGuardAccess.check("change-me-placehub-dev-secret-key-0123456789abcdef",
                "cGxhY2VodWItZGV2LWtleS0zMmJ5dGVzLWxvbmctISE=", "http://localhost:5173", "",
                "jdbc:h2:file:./data/placehub", "root");
        assertEquals(6, p.size(), p.toString());
    }

    @Test
    void rejectsShortStorageKey() {
        var p = ProductionGuardAccess.check("x".repeat(48), "c2hvcnQ=", "https://placements.pccoepune.org",
                "smtp.gmail.com", "jdbc:mysql://db/placehub", "a-long-db-password");
        assertEquals(1, p.size());
    }

    @Test
    void refusesTheDemoErp() {
        assertEquals(1, ProductionGuardAccess.checkErp("mock", "").size());
        assertEquals(1, ProductionGuardAccess.checkErp("http", "https://erp.example-college.edu/api").size());
        assertTrue(ProductionGuardAccess.checkErp("http", "https://erp.pccoepune.org/api").isEmpty());
    }
}
