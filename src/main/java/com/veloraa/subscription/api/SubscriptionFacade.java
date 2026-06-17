package com.veloraa.subscription.api;

import java.util.List;
import java.util.UUID;

/**
 * Public entry point for plans + entitlements. Other modules gate features through
 * {@link #entitled}; the org's plan also sizes its monthly credit allowance + daily AI cap.
 */
public interface SubscriptionFacade {

    /** The org's current plan (lazily creates a FREE subscription if none exists). */
    Plan plan(UUID organizationId);

    /** The org's subscription state for the UI. */
    SubscriptionView view(UUID organizationId);

    /** True if the org's plan unlocks {@code feature}. */
    boolean entitled(UUID organizationId, Feature feature);

    /** Seats included in the org's plan. */
    int seats(UUID organizationId);

    /** The org's per-day AI-action cap (from its plan). */
    int dailyAiCap(UUID organizationId);

    /** Switch an org to a plan (admin/manual until Stripe). Resets the period + grants the allowance. */
    void assignPlan(UUID organizationId, String planCode, UUID actorUserId);

    /** The plan catalog for the pricing UI. */
    List<PlanView> listPlans();
}
