package com.veloraa.analytics.web;

import com.veloraa.analytics.api.AnalyticsFacade;
import com.veloraa.analytics.api.DashboardView;
import com.veloraa.analytics.api.TeamPerformanceView;
import com.veloraa.auth.api.AuthPrincipal;
import com.veloraa.credit.api.CreditFacade;
import com.veloraa.org.api.OrgAccessFacade;
import com.veloraa.org.api.OrgRole;
import com.veloraa.shared.error.AppException;
import com.veloraa.subscription.api.Feature;
import com.veloraa.subscription.api.SubscriptionFacade;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** The org's analytics dashboard + (Agency/Scale) team performance. */
@RestController
@RequestMapping("/api/v1/orgs/{orgId}/analytics")
class AnalyticsController {

    private final AnalyticsFacade analytics;
    private final OrgAccessFacade orgAccess;
    private final SubscriptionFacade subscriptions;
    private final CreditFacade credit;

    AnalyticsController(AnalyticsFacade analytics, OrgAccessFacade orgAccess, SubscriptionFacade subscriptions,
                        CreditFacade credit) {
        this.analytics = analytics;
        this.orgAccess = orgAccess;
        this.subscriptions = subscriptions;
        this.credit = credit;
    }

    @GetMapping("/dashboard")
    DashboardView dashboard(@PathVariable UUID orgId, @AuthenticationPrincipal AuthPrincipal principal) {
        orgAccess.require(orgId, principal.userId(), OrgRole.MEMBER);
        return analytics.dashboard(orgId);
    }

    /** Team performance — Agency/Scale only, and only for org managers (owner/admin). */
    @GetMapping("/performance")
    TeamPerformanceView teamPerformance(@PathVariable UUID orgId, @AuthenticationPrincipal AuthPrincipal principal) {
        orgAccess.require(orgId, principal.userId(), OrgRole.ADMIN);
        if (!subscriptions.entitled(orgId, Feature.TEAM_ANALYTICS)) {
            throw AppException.forbidden("Team performance is an Agency/Scale feature — upgrade to monitor your team.");
        }
        return analytics.teamPerformance(orgId);
    }

    /** Set a member's rolling-30-day credit cap — workspace OWNER only, Agency/Scale only. */
    @PostMapping("/performance/members/{userId}/cap")
    void setMemberCap(@PathVariable UUID orgId, @PathVariable UUID userId,
                      @RequestBody CapRequest body, @AuthenticationPrincipal AuthPrincipal principal) {
        orgAccess.require(orgId, principal.userId(), OrgRole.OWNER);
        if (!subscriptions.entitled(orgId, Feature.TEAM_ANALYTICS)) {
            throw AppException.forbidden("Team credit controls are an Agency/Scale feature.");
        }
        credit.setMemberCap(orgId, userId, body.monthlyCap());
    }

    /** {@code monthlyCap} null or &le; 0 clears the cap (unlimited). */
    record CapRequest(Integer monthlyCap) {
    }
}
