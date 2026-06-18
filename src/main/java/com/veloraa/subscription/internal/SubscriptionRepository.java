package com.veloraa.subscription.internal;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

interface SubscriptionRepository extends JpaRepository<Subscription, UUID> {

    Optional<Subscription> findByOrganizationId(UUID organizationId);

    /** Subscriptions whose period has ended — due for renewal (the monthly sweep). */
    List<Subscription> findByCurrentPeriodEndBefore(Instant cutoff);

    /** Not-yet-reminded subscriptions whose period ends within the reminder window [from, to]. */
    List<Subscription> findByRenewalRemindedFalseAndCurrentPeriodEndBetween(Instant from, Instant to);
}
