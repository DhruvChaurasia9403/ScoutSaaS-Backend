package com.veloraa.analytics.web;

import com.veloraa.analytics.api.AnalyticsFacade;
import com.veloraa.analytics.api.DashboardView;
import com.veloraa.analytics.api.TeamPerformanceView;
import com.veloraa.auth.api.AuthPrincipal;
import com.veloraa.org.api.OrgAccessFacade;
import com.veloraa.org.api.OrgRole;
import com.veloraa.shared.error.AppException;
import com.veloraa.subscription.api.Feature;
import com.veloraa.subscription.api.SubscriptionFacade;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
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

    AnalyticsController(AnalyticsFacade analytics, OrgAccessFacade orgAccess, SubscriptionFacade subscriptions) {
        this.analytics = analytics;
        this.orgAccess = orgAccess;
        this.subscriptions = subscriptions;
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
}
