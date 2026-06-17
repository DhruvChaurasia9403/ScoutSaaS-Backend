package com.veloraa.subscription.api;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Public entry point for plans + entitlements. Other modules gate features through
 * {@link #entitled}; the org's plan also sizes its monthly credit allowance + daily AI cap.
 */
public interface SubscriptionFacade {

    /** The org's current plan (lazily creates a FREE subscription if none exists). */
    Plan plan(UUID organizationId);

    /**
     * The org's current plan code, READ-ONLY: returns the stored plan or {@code "FREE"} when the
     * org has no subscription row yet, WITHOUT creating one. For admin listings that must not
     * have the side effect of materialising a FREE subscription for every org they touch.
     */
    String planCodeOf(UUID organizationId);

    /** The org's subscription state for the UI. */
    SubscriptionView view(UUID organizationId);

    /** True if the org's plan unlocks {@code feature}. */
    boolean entitled(UUID organizationId, Feature feature);

    /** Seats included in the org's plan. */
    int seats(UUID organizationId);

    /** The org's per-day AI-action cap (from its plan). */
    int dailyAiCap(UUID organizationId);

    /** Max leads the org may hold in its roster (from its plan). */
    int maxRoster(UUID organizationId);

    /** Switch an org to a plan (admin/manual until Stripe). Resets the period + grants the allowance. */
    void assignPlan(UUID organizationId, String planCode, UUID actorUserId);

    /** The plan catalog for the pricing UI. */
    List<PlanView> listPlans();

    /** Public pricing payload: plans (with effective/admin-edited prices) + any active offer. */
    PricingView pricing();

    /** Admin: override a plan's price (USD cents) + monthly credits. */
    void updatePlanConfig(String planCode, int priceUsdCents, int monthlyCredits, UUID actorUserId);

    /** Admin: schedule a percentage offer (announced to all users when it starts). */
    OfferView scheduleOffer(int percentOff, String label, Instant startsAt, Instant endsAt, UUID actorUserId);

    /** Admin: all scheduled offers, newest first. */
    List<OfferView> listOffers();

    /** Admin: delete a scheduled offer. */
    void cancelOffer(UUID offerId, UUID actorUserId);
}
