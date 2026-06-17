package com.veloraa.config;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Refuses to start the application under the {@code prod} profile if any security
 * secret is missing, too short, or still the publicly-committed dev default.
 *
 * <p>Why this exists: the JWT secret is the trust anchor for the whole auth model
 * (including the platform ADMIN role), and the token-encryption key / suppression
 * salt protect Gmail tokens and contact-hash unlinkability. All three have a
 * convenient dev default in {@code application.yml} so local development just works
 * — but that default is in the repository, so a prod deploy that forgets to set the
 * real env var would silently boot on a value an attacker knows. Under {@code prod}
 * we make that a hard boot failure instead.
 *
 * <p>Local/test profiles intentionally keep the dev defaults; {@code JwtService}
 * still enforces a minimum JWT secret length everywhere.
 */
@Component
public class StartupSecretsValidator {

    private static final Logger log = LoggerFactory.getLogger(StartupSecretsValidator.class);

    // These MUST match the dev defaults declared in application.yml.
    private static final String DEV_JWT_SECRET =
            "dev-only-secret-please-change-0123456789-abcdefghijklmnopqrstuvwxyz";
    private static final String DEV_TOKEN_KEY = "dev-only-token-encryption-passphrase-change-me";
    private static final String DEV_EMAIL_SALT = "veloraa-dev-suppress-salt-change-me";

    private final Environment environment;
    private final String jwtSecret;
    private final String tokenKey;
    private final String emailSalt;
    private final int discoverySearchCost;

    StartupSecretsValidator(Environment environment,
                            @Value("${veloraa.auth.jwt.secret:}") String jwtSecret,
                            @Value("${veloraa.crypto.token-key:}") String tokenKey,
                            @Value("${veloraa.outreach.email-hash-salt:}") String emailSalt,
                            @Value("${veloraa.discovery.search-cost:2}") int discoverySearchCost) {
        this.environment = environment;
        this.jwtSecret = jwtSecret;
        this.tokenKey = tokenKey;
        this.emailSalt = emailSalt;
        this.discoverySearchCost = discoverySearchCost;
    }

    @PostConstruct
    void validate() {
        boolean production = Arrays.asList(environment.getActiveProfiles()).contains("prod");
        if (!production) {
            return; // dev defaults are intentional outside prod
        }
        List<String> problems = new ArrayList<>();
        check(problems, "JWT_SECRET (veloraa.auth.jwt.secret)", jwtSecret, DEV_JWT_SECRET, 32);
        check(problems, "TOKEN_ENCRYPTION_KEY (veloraa.crypto.token-key)", tokenKey, DEV_TOKEN_KEY, 16);
        check(problems, "SUPPRESS_HASH_SALT (veloraa.outreach.email-hash-salt)", emailSalt, DEV_EMAIL_SALT, 16);
        // A zero/negative search cost disables credit charging for discovery — fine for tests,
        // catastrophic in prod (unlimited free searches hammering the upstream source).
        if (discoverySearchCost <= 0) {
            problems.add("DISCOVERY_SEARCH_COST (veloraa.discovery.search-cost) must be >= 1 in prod "
                    + "(found " + discoverySearchCost + ") — a zero cost lets users run unlimited free searches.");
        }
        if (!problems.isEmpty()) {
            throw new IllegalStateException(
                    "Refusing to start under the 'prod' profile with insecure secrets:\n  - "
                            + String.join("\n  - ", problems)
                            + "\nGenerate strong, unique random values and provide them via environment variables.");
        }
        log.info("Startup secret validation passed (prod): JWT/token-key/email-salt are set and not dev defaults.");
    }

    private static void check(List<String> problems, String label, String value, String devDefault, int minLength) {
        if (value == null || value.isBlank()) {
            problems.add(label + " is not set.");
        } else if (value.equals(devDefault)) {
            problems.add(label + " is still the committed dev default (publicly known — must be changed).");
        } else if (value.length() < minLength) {
            problems.add(label + " is too short (minimum " + minLength + " characters).");
        }
    }
}
