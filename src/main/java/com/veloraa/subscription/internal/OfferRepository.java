package com.veloraa.subscription.internal;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

interface OfferRepository extends JpaRepository<Offer, UUID> {

    List<Offer> findAllByOrderByStartsAtDesc();

    /** The strongest currently-running offer (started, not yet ended). */
    Optional<Offer> findFirstByStartsAtLessThanEqualAndEndsAtGreaterThanEqualOrderByPercentOffDesc(
            Instant now, Instant now2);

    /** Offers that have started but whose announcement hasn't gone out yet. */
    List<Offer> findByNotifiedFalseAndStartsAtLessThanEqual(Instant now);
}
