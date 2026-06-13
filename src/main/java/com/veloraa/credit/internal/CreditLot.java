package com.veloraa.credit.internal;

import com.veloraa.credit.api.CreditSource;
import com.veloraa.shared.domain.AbstractCreatedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * A batch of granted credits with its own expiry. Credits are consumed FIFO by
 * soonest {@code expiresAt}. {@code remaining} is the only mutable field.
 */
@Entity
@Table(name = "credit_lots")
public class CreditLot extends AbstractCreatedEntity {

    @Column(name = "wallet_id", nullable = false, updatable = false)
    private UUID walletId;

    @Column(name = "amount", nullable = false, updatable = false)
    private int amount;

    @Column(name = "remaining", nullable = false)
    private int remaining;

    @Enumerated(EnumType.STRING)
    @Column(name = "source", nullable = false, updatable = false)
    private CreditSource source;

    @Column(name = "source_ref")
    private UUID sourceRef;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    protected CreditLot() {
    }

    public CreditLot(UUID walletId, int amount, CreditSource source, UUID sourceRef, Instant expiresAt) {
        this.walletId = walletId;
        this.amount = amount;
        this.remaining = amount;
        this.source = source;
        this.sourceRef = sourceRef;
        this.expiresAt = expiresAt;
    }

    public UUID getWalletId() {
        return walletId;
    }

    public int getAmount() {
        return amount;
    }

    public int getRemaining() {
        return remaining;
    }

    public CreditSource getSource() {
        return source;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    /** Take {@code n} credits from this lot. */
    public void consume(int n) {
        if (n < 0 || n > remaining) {
            throw new IllegalArgumentException(
                    "Cannot consume " + n + " from a lot with " + remaining + " remaining");
        }
        this.remaining -= n;
    }

    /** Return {@code n} credits to this lot (never exceeding the original amount). */
    public void restore(int n) {
        this.remaining = Math.min(this.remaining + n, this.amount);
    }

    /** Zero this lot when it expires. */
    public void expireNow() {
        this.remaining = 0;
    }
}
