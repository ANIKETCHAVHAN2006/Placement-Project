package com.pccoe.placement.config;

import org.hibernate.tool.schema.spi.SchemaManagementException;
import org.springframework.boot.diagnostics.AbstractFailureAnalyzer;
import org.springframework.boot.diagnostics.FailureAnalysis;

/**
 * Turns Hibernate's "Schema-validation: ..." start-up failure into plain instructions.
 * Registered in META-INF/spring.factories.
 */
public class SchemaMismatchAnalyzer extends AbstractFailureAnalyzer<SchemaManagementException> {
    @Override
    protected FailureAnalysis analyze(Throwable root, SchemaManagementException e) {
        return new FailureAnalysis(
                "The database does not match this version of PlaceHub: " + e.getMessage(),
                """
                Local demo database (H2): it was created by an older PlaceHub version. Stop the backend, delete the
                folders backend/data and backend/storage, and start again: fresh demo data is created.

                Server (MySQL): a database change is missing. Every change to the entities needs a new
                migration file in src/main/resources/db/migration/mysql and .../h2 (see README, "Database changes").
                Restore the last backup if the database was changed by hand.""",
                e);
    }
}
