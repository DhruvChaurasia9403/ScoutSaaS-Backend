package com.veloraa.subscription.api;

import java.util.List;

/** The public pricing payload: the plan catalog (with effective prices) + any active offer. */
public record PricingView(
        List<PlanView> plans,
        OfferView activeOffer) {
}
