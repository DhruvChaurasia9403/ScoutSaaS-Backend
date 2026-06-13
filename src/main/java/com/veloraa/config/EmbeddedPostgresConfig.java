package com.veloraa.config;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

import javax.sql.DataSource;
import java.io.IOException;
import java.io.UncheckedIOException;

/**
 * Starts a real, self-contained PostgreSQL for the {@code local} profile - no
 * Docker and no install required. Spring Boot's DataSource auto-configuration
 * backs off because this configuration supplies the {@link DataSource} bean.
 *
 * <p>The Postgres instance is a JVM-wide singleton (not a per-context bean) so the
 * test suite can spin up several Spring contexts - e.g. one that adds a mock bean -
 * while they all share one database. It runs in a fresh temp directory per JVM
 * (auto-cleaned on close via the shutdown hook), which avoids stale lock-file
 * collisions if a previous run was killed abnormally. Local data therefore does
 * NOT persist across restarts - point the {@code prod} profile at managed Postgres
 * (Neon) when you need durable data.
 */
@Configuration
@Profile("local")
public class EmbeddedPostgresConfig {

    private static volatile EmbeddedPostgres sharedInstance;

    private static synchronized EmbeddedPostgres shared() {
        if (sharedInstance == null) {
            try {
                sharedInstance = EmbeddedPostgres.builder().start();
            } catch (IOException e) {
                throw new UncheckedIOException("Failed to start embedded PostgreSQL", e);
            }
            Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                try {
                    sharedInstance.close();
                } catch (IOException ignored) {
                    // best-effort shutdown
                }
            }, "embedded-postgres-shutdown"));
        }
        return sharedInstance;
    }

    @Bean
    public DataSource dataSource() {
        return shared().getPostgresDatabase();
    }
}
