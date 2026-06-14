package com.veloraa.auth.internal;

import com.veloraa.shared.domain.AbstractCreatedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.util.UUID;

/** One successful referral attribution: who referred whom, and how many credits it paid. */
@Entity
@Table(name = "referrals")
class Referral extends AbstractCreatedEntity {

    @Column(name = "referrer_user_id", nullable = false, updatable = false)
    private UUID referrerUserId;

    @Column(name = "referred_user_id", nullable = false, updatable = false)
    private UUID referredUserId;

    @Column(name = "credits_awarded", nullable = false, updatable = false)
    private int creditsAwarded;

    protected Referral() {
    }

    Referral(UUID referrerUserId, UUID referredUserId, int creditsAwarded) {
        this.referrerUserId = referrerUserId;
        this.referredUserId = referredUserId;
        this.creditsAwarded = creditsAwarded;
    }
}
