package com.veloraa.config;

import org.junit.jupiter.api.Test;
import org.springframework.core.env.Environment;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Context-free coverage of the CRITICAL fail-fast: under the {@code prod} profile the
 * app must refuse to start on the committed dev defaults (or a blank/short secret),
 * while local/test keep them for convenience.
 */
class StartupSecretsValidatorTest {

    private static final String DEV_JWT = "dev-only-secret-please-change-0123456789-abcdefghijklmnopqrstuvwxyz";
    private static final String DEV_TOKEN = "dev-only-token-encryption-passphrase-change-me";
    private static final String DEV_SALT = "veloraa-dev-suppress-salt-change-me";

    private static final String STRONG_JWT = "this-is-a-strong-unique-prod-jwt-secret-0123456789";
    private static final String STRONG_TOKEN = "strong-unique-token-encryption-key";
    private static final String STRONG_SALT = "strong-unique-suppression-salt";

    private static Environment profile(String... active) {
        Environment env = mock(Environment.class);
        when(env.getActiveProfiles()).thenReturn(active);
        return env;
    }

    @Test
    void prodWithDevDefaultsRefusesToStart() {
        StartupSecretsValidator validator =
                new StartupSecretsValidator(profile("prod"), DEV_JWT, DEV_TOKEN, DEV_SALT);
        assertThrows(IllegalStateException.class, validator::validate);
    }

    @Test
    void prodWithBlankJwtRefusesToStart() {
        StartupSecretsValidator validator =
                new StartupSecretsValidator(profile("prod"), "", STRONG_TOKEN, STRONG_SALT);
        assertThrows(IllegalStateException.class, validator::validate);
    }

    @Test
    void prodWithStrongUniqueSecretsStarts() {
        StartupSecretsValidator validator =
                new StartupSecretsValidator(profile("prod"), STRONG_JWT, STRONG_TOKEN, STRONG_SALT);
        assertDoesNotThrow(validator::validate);
    }

    @Test
    void localProfileKeepsDevDefaults() {
        StartupSecretsValidator validator =
                new StartupSecretsValidator(profile("local"), DEV_JWT, DEV_TOKEN, DEV_SALT);
        assertDoesNotThrow(validator::validate);
    }
}
