package com.veloraa.auth.internal;

import com.veloraa.shared.domain.AbstractCreatedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * A single-use, short-lived token for email verification or password reset. Only the
 * SHA-256 hash of the raw token is stored; the raw token lives only in the emailed
 * link. Consumed exactly once (see {@link AuthTokenService}).
 */
@Entity
@Table(name = "user_auth_tokens")
class UserAuthToken extends AbstractCreatedEntity {

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Enumerated(EnumType.STRING)
    @Column(name = "purpose", nullable = false, updatable = false, length = 20)
    private TokenPurpose purpose;

    @Column(name = "token_hash", nullable = false, updatable = false, length = 64)
    private String tokenHash;

    @Column(name = "expires_at", nullable = false, updatable = false)
    private Instant expiresAt;

    @Column(name = "used_at")
    private Instant usedAt;

    protected UserAuthToken() {
    }

    UserAuthToken(UUID userId, TokenPurpose purpose, String tokenHash, Instant expiresAt) {
        this.userId = userId;
        this.purpose = purpose;
        this.tokenHash = tokenHash;
        this.expiresAt = expiresAt;
    }

    UUID getUserId() {
        return userId;
    }

    TokenPurpose getPurpose() {
        return purpose;
    }

    boolean isUsed() {
        return usedAt != null;
    }

    boolean isExpired(Instant now) {
        return now.isAfter(expiresAt);
    }

    void markUsed(Instant when) {
        this.usedAt = when;
    }
}
