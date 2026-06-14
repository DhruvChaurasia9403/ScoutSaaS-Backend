package com.veloraa.auth.internal;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.UUID;

interface ReferralRepository extends JpaRepository<Referral, UUID> {

    boolean existsByReferredUserId(UUID referredUserId);

    /** Rewarded referrals (credits > min) for a referrer since {@code after} — drives the daily cap. */
    long countByReferrerUserIdAndCreditsAwardedGreaterThanAndCreatedAtAfter(UUID referrerUserId, int min, Instant after);

    long countByReferrerUserId(UUID referrerUserId);

    @Query("select coalesce(sum(r.creditsAwarded), 0) from Referral r where r.referrerUserId = :id")
    long sumCreditsAwarded(@Param("id") UUID referrerUserId);
}
