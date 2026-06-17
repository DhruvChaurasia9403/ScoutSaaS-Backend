package com.veloraa.subscription.api;

import java.util.List;

/** A plan in the public catalog (for the pricing UI). */
public record PlanView(
        String code,
        String name,
        int priceUsdCents,
        int monthlyCredits,
        int dailyAiCap,
        int seats,
        List<String> features) {
}
