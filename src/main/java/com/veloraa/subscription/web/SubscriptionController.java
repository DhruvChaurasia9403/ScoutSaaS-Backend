package com.veloraa.subscription.web;

import com.veloraa.auth.api.AuthPrincipal;
import com.veloraa.auth.api.PlatformRole;
import com.veloraa.org.api.OrgAccessFacade;
import com.veloraa.org.api.OrgRole;
import com.veloraa.shared.error.AppException;
import com.veloraa.subscription.api.PlanView;
import com.veloraa.subscription.api.SubscriptionFacade;
import com.veloraa.subscription.api.SubscriptionView;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** Plan catalog, an org's current subscription, and admin plan assignment (until Stripe). */
@RestController
@RequestMapping("/api/v1")
class SubscriptionController {

    private final SubscriptionFacade subscriptions;
    private final OrgAccessFacade orgAccess;

    SubscriptionController(SubscriptionFacade subscriptions, OrgAccessFacade orgAccess) {
        this.subscriptions = subscriptions;
        this.orgAccess = orgAccess;
    }

    /** Public plan catalog (any authenticated user). */
    @GetMapping("/subscription/plans")
    List<PlanView> plans() {
        return subscriptions.listPlans();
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
        if (principal == null || principal.role() != PlatformRole.ADMIN) {
            throw AppException.forbidden("Platform admin access required.");
        }
        subscriptions.assignPlan(orgId, body.planCode(), principal.userId());
        return subscriptions.view(orgId);
    }

    record AssignPlanRequest(String planCode) {
    }
}
