package com.veloraa.inbox.internal;

import com.veloraa.shared.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * A user's connected Gmail account (maps the {@code oauth_connections} table).
 * OAuth tokens are stored AES-256-GCM encrypted. Carries a simple per-day send
 * counter used as a deliverability / abuse throttle.
 */
@Entity
@Table(name = "oauth_connections")
public class GmailConnection extends BaseEntity {

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "provider", nullable = false, updatable = false)
    private String provider = "GMAIL";

    @Column(name = "provider_email", nullable = false)
    private String providerEmail;

    @Column(name = "access_token_enc", nullable = false)
    private byte[] accessTokenEnc;

    @Column(name = "refresh_token_enc", nullable = false)
    private byte[] refreshTokenEnc;

    @Column(name = "token_expires_at")
    private Instant tokenExpiresAt;

    @Column(name = "history_id")
    private Long historyId;

    @Column(name = "can_read", nullable = false)
    private boolean canRead = false;

    @Column(name = "status", nullable = false)
    private String status = "ACTIVE";

    @Column(name = "daily_sent_count", nullable = false)
    private int dailySentCount;

    @Column(name = "daily_sent_date")
    private LocalDate dailySentDate;

    protected GmailConnection() {
    }

    GmailConnection(UUID userId, String providerEmail, byte[] accessTokenEnc, byte[] refreshTokenEnc,
                    Instant tokenExpiresAt, boolean canRead) {
        this.userId = userId;
        this.provider = "GMAIL";
        this.providerEmail = providerEmail;
        this.accessTokenEnc = accessTokenEnc;
        this.refreshTokenEnc = refreshTokenEnc;
        this.tokenExpiresAt = tokenExpiresAt;
        this.canRead = canRead;
        this.status = "ACTIVE";
    }

    public String getProviderEmail() {
        return providerEmail;
    }

    public boolean canRead() {
        return canRead;
    }

    public byte[] getAccessTokenEnc() {
        return accessTokenEnc;
    }

    public byte[] getRefreshTokenEnc() {
        return refreshTokenEnc;
    }

    /** Replace all tokens (used on (re)connect). */
    void connect(String providerEmail, byte[] accessTokenEnc, byte[] refreshTokenEnc, Instant tokenExpiresAt,
                 boolean canRead) {
        this.providerEmail = providerEmail;
        this.accessTokenEnc = accessTokenEnc;
        this.refreshTokenEnc = refreshTokenEnc;
        this.tokenExpiresAt = tokenExpiresAt;
        this.canRead = canRead;
        this.status = "ACTIVE";
    }

    /** Update just the access token after a refresh. */
    void refreshedAccessToken(byte[] accessTokenEnc, Instant tokenExpiresAt) {
        this.accessTokenEnc = accessTokenEnc;
        this.tokenExpiresAt = tokenExpiresAt;
    }

    boolean isAccessTokenExpired(Instant now) {
        return tokenExpiresAt == null || now.isAfter(tokenExpiresAt.minusSeconds(60));
    }

    boolean withinDailyLimit(LocalDate today, int limit) {
        int used = today.equals(dailySentDate) ? dailySentCount : 0;
        return used < limit;
    }

    void recordSend(LocalDate today) {
        if (!today.equals(dailySentDate)) {
            dailySentDate = today;
            dailySentCount = 0;
        }
        dailySentCount++;
    }
}
