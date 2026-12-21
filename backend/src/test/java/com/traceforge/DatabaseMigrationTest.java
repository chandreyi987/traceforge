package com.traceforge;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import java.sql.DriverManager;
import static org.junit.jupiter.api.Assertions.*;

@Testcontainers(disabledWithoutDocker = true)
class DatabaseMigrationTest {
    @Container static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18.7");

    @Test void flywayBuildsSchemaOnSupportedPostgres() throws Exception {
        Flyway.configure().dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
            .locations("filesystem:src/main/resources/db/migration").load().migrate();
        try (var connection = DriverManager.getConnection(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
             var statement = connection.createStatement();
             var rows = statement.executeQuery("select count(*) from information_schema.tables where table_schema='public'")) {
            assertTrue(rows.next());
            assertTrue(rows.getInt(1) >= 15);
        }
    }
}
