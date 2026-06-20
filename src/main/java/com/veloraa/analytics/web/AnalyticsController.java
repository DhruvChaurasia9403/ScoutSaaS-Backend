package com.veloraa.analytics.web;

import com.veloraa.analytics.api.AnalyticsFacade;
import com.veloraa.analytics.api.DashboardView;
import com.veloraa.analytics.api.TeamPerformanceView;
import com.veloraa.auth.api.AuthPrincipal;
import com.veloraa.credit.api.CreditFacade;
import com.veloraa.org.api.OrgAccessFacade;
import com.veloraa.org.api.OrgRole;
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
    private final CreditFacade credit;

    AnalyticsController(AnalyticsFacade analytics, OrgAccessFacade orgAccess, CreditFacade credit) {
        this.analytics = analytics;
        this.orgAccess = orgAccess;
        this.credit = credit;
    }

    @GetMapping("/dashboard")
    DashboardView dashboard(@PathVariable UUID orgId, @AuthenticationPrincipal AuthPrincipal principal) {
        orgAccess.require(orgId, principal.userId(), OrgRole.MEMBER);
        return analytics.dashboard(orgId);
    }

    /**
     * Team Admin console — org managers (owner/admin) only. Membership/role is the security boundary;
     * a single-seat owner just sees themselves, so no plan gate is needed here.
     */
    @GetMapping("/performance")
    TeamPerformanceView teamPerformance(@PathVariable UUID orgId, @AuthenticationPrincipal AuthPrincipal principal) {
        orgAccess.require(orgId, principal.userId(), OrgRole.ADMIN);
        return analytics.teamPerformance(orgId);
    }

    /** Set a member's rolling-30-day credit cap — workspace OWNER only. */
    @PostMapping("/performance/members/{userId}/cap")
    void setMemberCap(@PathVariable UUID orgId, @PathVariable UUID userId,
                      @RequestBody CapRequest body, @AuthenticationPrincipal AuthPrincipal principal) {
        orgAccess.require(orgId, principal.userId(), OrgRole.OWNER);
        credit.setMemberCap(orgId, userId, body.monthlyCap());
    }

    /** {@code monthlyCap} null or &le; 0 clears the cap (unlimited). */
    record CapRequest(Integer monthlyCap) {
    }
}
