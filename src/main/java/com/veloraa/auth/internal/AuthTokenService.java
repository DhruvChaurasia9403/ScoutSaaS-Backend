package com.veloraa.auth.internal;

import com.veloraa.shared.error.AppException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;

/**
 * Issues and consumes single-use email-verification / password-reset tokens. The raw
 * token (returned to the caller for the emailed link) is never stored — only its
 * SHA-256 hash. Consuming validates purpose, expiry and single-use atomically.
 */
@Service
class AuthTokenService {

    private final UserAuthTokenRepository tokens;
    private final SecureRandom random = new SecureRandom();

    AuthTokenService(UserAuthTokenRepository tokens) {
        this.tokens = tokens;
    }

    /**
     * Issue a fresh token, invalidating any outstanding tokens of the same purpose for
     * the user so only the newest emailed link works. Returns the RAW token.
     */
    @Transactional
    String issue(UUID userId, TokenPurpose purpose, Duration ttl) {
        tokens.invalidateOutstanding(userId, purpose, Instant.now());
        String raw = randomToken();
        tokens.save(new UserAuthToken(userId, purpose, sha256(raw), Instant.now().plus(ttl)));
        return raw;
    }

    /** True if a still-valid token of this purpose was issued within {@code window} (anti email-bombing). */
    @Transactional(readOnly = true)
    boolean issuedWithin(UUID userId, TokenPurpose purpose, Duration window) {
        return tokens.findFirstByUserIdAndPurposeOrderByCreatedAtDesc(userId, purpose)
                .filter(token -> !token.isUsed())
                .map(token -> token.getCreatedAt() != null
                        && token.getCreatedAt().isAfter(Instant.now().minus(window)))
                .orElse(false);
    }

    /**
     * Validate and consume a raw token, returning the user id. Throws if the token is
     * unknown, of the wrong purpose, already used, or expired.
     */
    @Transactional
    UUID consume(String rawToken, TokenPurpose purpose) {
        if (rawToken == null || rawToken.isBlank()) {
            throw AppException.unauthenticated("Invalid or expired link.");
        }
        UserAuthToken token = tokens.findByTokenHash(sha256(rawToken))
                .orElseThrow(() -> AppException.unauthenticated("Invalid or expired link."));
        Instant now = Instant.now();
        if (token.getPurpose() != purpose || token.isUsed() || token.isExpired(now)) {
            throw AppException.unauthenticated("Invalid or expired link.");
        }
        token.markUsed(now);
        return token.getUserId();
    }

    private String randomToken() {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String sha256(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }
}
