package com.veloraa.subscription.web;

import com.veloraa.auth.api.AuthPrincipal;
import com.veloraa.auth.api.PlatformRole;
import com.veloraa.org.api.OrgAccessFacade;
import com.veloraa.org.api.OrgRole;
import com.veloraa.shared.error.AppException;
import com.veloraa.subscription.api.OfferView;
import com.veloraa.subscription.api.PricingView;
import com.veloraa.subscription.api.SubscriptionFacade;
import com.veloraa.subscription.api.SubscriptionView;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Public pricing, an org's current subscription, and admin plan/offer management. */
@RestController
@RequestMapping("/api/v1")
class SubscriptionController {

    private final SubscriptionFacade subscriptions;
    private final OrgAccessFacade orgAccess;

    SubscriptionController(SubscriptionFacade subscriptions, OrgAccessFacade orgAccess) {
        this.subscriptions = subscriptions;
        this.orgAccess = orgAccess;
    }

    /** Public plan catalog + any active offer (used by the landing pricing). */
    @GetMapping("/subscription/plans")
    PricingView plans() {
        return subscriptions.pricing();
    }

    /** The org's current plan + period. */
    @GetMapping("/orgs/{orgId}/subscription")
    SubscriptionView current(@PathVariable UUID orgId, @AuthenticationPrincipal AuthPrincipal principal) {
        orgAccess.require(orgId, principal.userId(), OrgRole.MEMBER);
        return subscriptions.view(orgId);
    }

    /** Platform-admin: assign an org to a plan (manual until Stripe billing is wired). */
    @PostMapping("/admin/orgs/{orgId}/plan")
    SubscriptionView assign(@PathVariable UUID orgId,
                            @RequestBody AssignPlanRequest body,
                            @AuthenticationPrincipal AuthPrincipal principal) {
        requireAdmin(principal);
        subscriptions.assignPlan(orgId, body.planCode(), principal.userId());
        return subscriptions.view(orgId);
    }

    /** Platform-admin: edit a plan's price + monthly credits. Returns the refreshed catalog. */
    @PutMapping("/admin/plans/{planCode}")
    PricingView updatePlan(@PathVariable String planCode,
                           @RequestBody UpdatePlanRequest body,
                           @AuthenticationPrincipal AuthPrincipal principal) {
        requireAdmin(principal);
        subscriptions.updatePlanConfig(planCode, body.priceUsdCents(), body.monthlyCredits(), principal.userId());
        return subscriptions.pricing();
    }

    /** Platform-admin: all scheduled offers. */
    @GetMapping("/admin/offers")
    List<OfferView> offers(@AuthenticationPrincipal AuthPrincipal principal) {
        requireAdmin(principal);
        return subscriptions.listOffers();
    }

    /** Platform-admin: schedule a % offer (announced to all users when it starts). */
    @PostMapping("/admin/offers")
    OfferView scheduleOffer(@RequestBody ScheduleOfferRequest body, @AuthenticationPrincipal AuthPrincipal principal) {
        requireAdmin(principal);
        return subscriptions.scheduleOffer(body.percentOff(), body.label(), body.startsAt(), body.endsAt(), principal.userId());
    }

    /** Platform-admin: delete a scheduled offer. */
    @DeleteMapping("/admin/offers/{offerId}")
    void cancelOffer(@PathVariable UUID offerId, @AuthenticationPrincipal AuthPrincipal principal) {
        requireAdmin(principal);
        subscriptions.cancelOffer(offerId, principal.userId());
    }

    private static void requireAdmin(AuthPrincipal principal) {
        if (principal == null || principal.role() != PlatformRole.ADMIN) {
            throw AppException.forbidden("Platform admin access required.");
        }
    }

    record AssignPlanRequest(String planCode) {
    }

    record UpdatePlanRequest(int priceUsdCents, int monthlyCredits) {
    }

    record ScheduleOfferRequest(int percentOff, String label, Instant startsAt, Instant endsAt) {
    }
}
