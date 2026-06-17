package com.veloraa.subscription.api;

import java.time.Instant;
import java.util.List;

/** An organization's current subscription state (for the in-app plan display). */
public record SubscriptionView(
        String planCode,
        String planName,
        int monthlyCredits,
        int seats,
        int maxRoster,
        Instant currentPeriodEnd,
        List<String> features) {
}
