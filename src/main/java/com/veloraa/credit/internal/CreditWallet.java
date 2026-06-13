package com.veloraa.credit.internal;

import com.veloraa.shared.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.util.UUID;

/**
 * One wallet per organization. {@code cachedBalance} is a denormalized fast-read
 * value maintained in lockstep with lot movements; the lots are the truth and
 * {@link CreditMaintenanceService#reconcile} corrects any drift.
 */
@Entity
@Table(name = "credit_wallets")
public class CreditWallet extends BaseEntity {

    @Column(name = "organization_id", nullable = false, updatable = false)
    private UUID organizationId;

    @Column(name = "cached_balance", nullable = false)
    private int cachedBalance;

    protected CreditWallet() {
    }

    public CreditWallet(UUID organizationId) {
        this.organizationId = organizationId;
        this.cachedBalance = 0;
    }

    public UUID getOrganizationId() {
        return organizationId;
    }

    public int getCachedBalance() {
        return cachedBalance;
    }

    /** Apply a signed delta to the cached balance, clamped at zero. */
    public void addToCachedBalance(int delta) {
        this.cachedBalance = Math.max(this.cachedBalance + delta, 0);
    }

    public void setCachedBalance(int value) {
        this.cachedBalance = Math.max(value, 0);
    }
}
