package com.pccoe.placement;

import com.icegreen.greenmail.junit5.GreenMailExtension;
import com.icegreen.greenmail.util.ServerSetupTest;
import com.pccoe.placement.monitor.ErrorCounter;
import com.pccoe.placement.monitor.HealthMonitor;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

/** Change 4: health checks and the alert emails they send. */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:healthtest;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "app.storage.documents-dir=target/healthtest-storage/docs",
        "app.storage.logos-dir=target/healthtest-storage/logos",
        "app.seed.enabled=false",
        "spring.mail.host=127.0.0.1", "spring.mail.port=3025",
        "app.monitor.alert-emails=tpo@pccoepune.org, it-cell@pccoepune.org",
        "app.monitor.initial-delay-ms=3600000"
})
class HealthMonitorTest {
    @RegisterExtension
    static GreenMailExtension smtp = new GreenMailExtension(ServerSetupTest.SMTP);

    @Autowired HealthMonitor monitor;
    @Autowired ErrorCounter errors;

    private HealthMonitor.Check get(String key) {
        return monitor.run().stream().filter(c -> c.key().equals(key)).findFirst().orElseThrow();
    }

    private long mails(String subjectStart) {
        return Arrays.stream(smtp.getReceivedMessages()).filter(m -> { try { return m.getSubject().startsWith(subjectStart); } catch (Exception e) { return false; } }).count();
    }

    @Test
    void backupCheckAlertsOnceAndAgainWhenFixed() throws Exception {
        assertEquals(HealthMonitor.Status.OFF, get("backups").status(), "not checked when no backup folder is connected");

        Path dir = Files.createTempDirectory("backups");
        ReflectionTestUtils.setField(monitor, "backupDir", dir.toString());
        HealthMonitor.Check none = get("backups");
        assertEquals(HealthMonitor.Status.FAIL, none.status());
        assertEquals(2, mails("[PlaceHub] Problem: Backups"), "one email to each of the two recipients");

        Files.createDirectories(dir.resolve("daily"));
        Path old = Files.writeString(dir.resolve("daily/placehub_2026-11-14_0230.tar.age"), "x");
        Files.setLastModifiedTime(old, FileTime.from(Instant.now().minusSeconds(30 * 3600)));
        HealthMonitor.Check stale = get("backups");
        assertEquals(HealthMonitor.Status.FAIL, stale.status());
        assertTrue(stale.detail().contains("30 hours ago"), stale.detail());
        assertEquals(2, mails("[PlaceHub] Problem: Backups"), "no repeat emails while it keeps failing (until 12 hours pass)");

        Files.writeString(dir.resolve("daily/placehub_2026-11-16_0230.tar.age"), "fresh backup");
        HealthMonitor.Check ok = get("backups");
        assertEquals(HealthMonitor.Status.OK, ok.status());
        assertTrue(ok.detail().startsWith("Last backup"), ok.detail());
        assertEquals(2, mails("[PlaceHub] Fixed: Backups"));
        String body = smtp.getReceivedMessages()[0].getContent().toString();
        assertTrue(body.contains("daily backup timer"), body);
        ReflectionTestUtils.setField(monitor, "backupDir", "");
    }

    @Test
    void manyServerErrorsFail() {
        assertEquals(HealthMonitor.Status.OK, get("errors").status());
        for (int i = 0; i < 6; i++) errors.record();
        assertEquals(HealthMonitor.Status.WARN, get("errors").status());
        for (int i = 0; i < 20; i++) errors.record();
        HealthMonitor.Check c = get("errors");
        assertEquals(HealthMonitor.Status.FAIL, c.status());
        assertTrue(c.detail().contains("docker compose logs backend"));
    }

    @Test
    void otherChecks() {
        assertEquals(HealthMonitor.Status.OK, get("database").status());
        assertEquals(HealthMonitor.Status.OK, get("allowance").status());
        assertNotEquals(HealthMonitor.Status.FAIL, get("disk").status());
        assertEquals(HealthMonitor.Status.OFF, get("certificate").status(), "local development isn't on HTTPS");
        assertEquals(java.util.List.of("tpo@pccoepune.org", "it-cell@pccoepune.org"), monitor.recipients());
    }
}
