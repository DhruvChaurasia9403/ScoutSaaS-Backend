package com.veloraa.subscription.api;

import java.time.Instant;

/** A scheduled percentage offer. {@code active} = currently running (started, not ended). */
public record OfferView(
        String id,
        int percentOff,
        String label,
        Instant startsAt,
        Instant endsAt,
        boolean active) {
}
