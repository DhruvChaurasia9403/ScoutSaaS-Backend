package com.veloraa.credit.internal;

import com.veloraa.shared.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.util.UUID;

/** A per-member rolling-30-day credit cap within an org (set by the workspace owner). */
@Entity
@Table(name = "member_credit_caps")
class MemberCreditCap extends BaseEntity {

    @Column(name = "organization_id", nullable = false, updatable = false)
    private UUID organizationId;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "monthly_cap", nullable = false)
    private int monthlyCap;

    protected MemberCreditCap() {
    }

    MemberCreditCap(UUID organizationId, UUID userId, int monthlyCap) {
        this.organizationId = organizationId;
        this.userId = userId;
        this.monthlyCap = monthlyCap;
    }

    UUID getUserId() {
        return userId;
    }

    int getMonthlyCap() {
        return monthlyCap;
    }

    void setMonthlyCap(int monthlyCap) {
        this.monthlyCap = monthlyCap;
    }
}
