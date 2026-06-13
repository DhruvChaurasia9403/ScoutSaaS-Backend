package com.veloraa;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.HashSet;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Foundation smoke test: boots the full Spring context against the embedded
 * PostgreSQL ('local' profile), which forces Flyway to run every migration, then
 * asserts the core tables exist. This is the regression guard for the foundation -
 * it fails loudly if a migration breaks or the context can't start.
 */
@SpringBootTest
@ActiveProfiles("local")
class ApplicationSmokeTest {

    @Autowired
    private DataSource dataSource;

    @Test
    void contextLoadsAndCoreSchemaIsMigrated() throws Exception {
        Set<String> tables = new HashSet<>();
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement();
             ResultSet rs = statement.executeQuery(
                     "SELECT table_name FROM information_schema.tables WHERE table_schema = 'public'")) {
            while (rs.next()) {
                tables.add(rs.getString("table_name"));
            }
        }

        assertThat(tables)
                .contains("users", "organizations", "organization_members",
                        "credit_wallets", "credit_lots", "credit_ledger",
                        "jobs", "outbox", "audit_logs", "feature_flags", "events")
                .contains("flyway_schema_history");
    }
}
