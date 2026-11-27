package com.pccoe.placement;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.io.IOException;
import java.nio.file.*;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/** Database versions: every change exists for both databases, and start-up applies them all. */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:migtest;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "app.storage.documents-dir=target/migtest-storage/docs",
        "app.storage.logos-dir=target/migtest-storage/logos",
        "app.seed.enabled=false"
})
class MigrationTest {
    @Autowired Flyway flyway;

    private static Set<String> versions(String vendor) throws IOException {
        try (Stream<Path> s = Files.list(Path.of("src/main/resources/db/migration", vendor))) {
            return s.map(p -> p.getFileName().toString()).filter(n -> n.matches("V\\d+__.+\\.sql"))
                    .collect(Collectors.toCollection(TreeSet::new));
        }
    }

    @Test
    void h2AndMysqlHaveTheSameMigrations() throws IOException {
        assertEquals(versions("h2"), versions("mysql"),
                "Every migration needs an H2 and a MySQL version with the same file name");
    }

    @Test
    void startupAppliesEveryMigration() throws IOException {
        var info = flyway.info();
        assertEquals(0, info.pending().length, "nothing left to apply");
        int newest = versions("h2").stream().mapToInt(n -> Integer.parseInt(n.substring(1, n.indexOf("__")))).max().orElseThrow();
        assertEquals(String.valueOf(newest), info.current().getVersion().getVersion());
    }
}
