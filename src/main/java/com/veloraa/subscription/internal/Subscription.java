package com.veloraa.subscription.internal;

import com.veloraa.shared.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/** One row per org: which plan it's on and the current billing period. */
@Entity
@Table(name = "subscriptions")
class Subscription extends BaseEntity {

    @Column(name = "organization_id", nullable = false, updatable = false, unique = true)
    private UUID organizationId;

    @Column(name = "plan_code", nullable = false)
    private String planCode;

    @Column(name = "current_period_start", nullable = false)
    private Instant currentPeriodStart;

    @Column(name = "current_period_end", nullable = false)
    private Instant currentPeriodEnd;

    /** True once we've sent the "renews soon" reminder for the CURRENT period; reset on each new period. */
    @Column(name = "renewal_reminded", nullable = false)
    private boolean renewalReminded = false;

    protected Subscription() {
    }

    Subscription(UUID organizationId, String planCode, Instant start, Instant end) {
        this.organizationId = organizationId;
        this.planCode = planCode;
        this.currentPeriodStart = start;
        this.currentPeriodEnd = end;
    }

    UUID getOrganizationId() {
        return organizationId;
    }

    String getPlanCode() {
        return planCode;
    }

    Instant getCurrentPeriodStart() {
        return currentPeriodStart;
    }

    Instant getCurrentPeriodEnd() {
        return currentPeriodEnd;
    }

    void setPlanCode(String planCode) {
        this.planCode = planCode;
    }

    void setPeriod(Instant start, Instant end) {
        this.currentPeriodStart = start;
        this.currentPeriodEnd = end;
        this.renewalReminded = false; // a fresh period re-arms the "renews soon" reminder
    }

    boolean isRenewalReminded() {
        return renewalReminded;
    }

    void markRenewalReminded() {
        this.renewalReminded = true;
    }
}
