package com.veloraa.auth.internal;

import com.veloraa.shared.error.AppException;
import com.veloraa.shared.id.UuidV7;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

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
 * Issues and rotates opaque refresh tokens. Only the SHA-256 hash is persisted;
 * the raw token lives only in the client's HttpOnly cookie. Each refresh rotates
 * the token within its family; presenting a revoked token burns the family.
 */
@Service
public class RefreshTokenService {

    private final RefreshTokenRepository tokens;
    private final Duration ttl;
    private final TransactionTemplate burnFamilyTx;
    private final SecureRandom random = new SecureRandom();

    RefreshTokenService(RefreshTokenRepository tokens, AuthProperties properties,
                        PlatformTransactionManager transactionManager) {
        this.tokens = tokens;
        this.ttl = properties.getRefresh().getTtl();
        this.burnFamilyTx = new TransactionTemplate(transactionManager);
        this.burnFamilyTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    /** Start a brand-new token family for a fresh login. */
    @Transactional
    public Issued issueNewFamily(UUID userId) {
        String raw = randomToken();
        Instant expiresAt = Instant.now().plus(ttl);
        tokens.save(new RefreshToken(userId, UuidV7.generate(), sha256(raw), expiresAt));
        return new Issued(raw, expiresAt);
    }

    /** Validate and rotate a refresh token. Throws {@code UNAUTHENTICATED} on any problem. */
    @Transactional
    public Rotated rotate(String rawToken) {
        RefreshToken current = tokens.findByTokenHash(sha256(rawToken))
                .orElseThrow(() -> AppException.unauthenticated("Invalid refresh token."));
        Instant now = Instant.now();

        if (current.isRevoked()) {
            // A revoked token being reused means it was likely stolen. Burn the whole
            // family in its OWN transaction so the revocation is committed even though
            // we immediately throw (which rolls back THIS method's transaction).
            UUID familyId = current.getFamilyId();
            burnFamilyTx.executeWithoutResult(status -> tokens.revokeFamily(familyId, Instant.now()));
            throw AppException.unauthenticated("Refresh token reuse detected; please sign in again.");
        }
        if (current.isExpired(now)) {
            throw AppException.unauthenticated("Refresh token expired; please sign in again.");
        }

        String raw = randomToken();
        Instant expiresAt = now.plus(ttl);
        RefreshToken next = tokens.saveAndFlush(
                new RefreshToken(current.getUserId(), current.getFamilyId(), sha256(raw), expiresAt));
        current.revoke(now);
        current.replaceWith(next.getId());
        return new Rotated(raw, expiresAt, current.getUserId());
    }

    /** Revoke the whole family the given token belongs to (logout). No-op if unknown. */
    @Transactional
    public void revokeFamilyOf(String rawToken) {
        tokens.findByTokenHash(sha256(rawToken))
                .ifPresent(token -> tokens.revokeFamily(token.getFamilyId(), Instant.now()));
    }

    /** Revoke EVERY active session for a user (password change / reset). */
    @Transactional
    public void revokeAllForUser(UUID userId) {
        tokens.revokeAllForUser(userId, Instant.now());
    }

    private String randomToken() {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String sha256(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest); // 64 lowercase hex chars
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    public record Issued(String rawToken, Instant expiresAt) {
    }

    public record Rotated(String rawToken, Instant expiresAt, UUID userId) {
    }
}
