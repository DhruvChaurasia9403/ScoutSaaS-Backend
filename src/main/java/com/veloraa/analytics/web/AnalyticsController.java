package com.veloraa.analytics.web;

import com.veloraa.analytics.api.AnalyticsFacade;
import com.veloraa.analytics.api.DashboardView;
import com.veloraa.auth.api.AuthPrincipal;
import com.veloraa.org.api.OrgAccessFacade;
import com.veloraa.org.api.OrgRole;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** The org's analytics dashboard. */
@RestController
@RequestMapping("/api/v1/orgs/{orgId}/analytics")
class AnalyticsController {

    private final AnalyticsFacade analytics;
    private final OrgAccessFacade orgAccess;

    AnalyticsController(AnalyticsFacade analytics, OrgAccessFacade orgAccess) {
        this.analytics = analytics;
        this.orgAccess = orgAccess;
    }

    @GetMapping("/dashboard")
    DashboardView dashboard(@PathVariable UUID orgId, @AuthenticationPrincipal AuthPrincipal principal) {
        orgAccess.require(orgId, principal.userId(), OrgRole.MEMBER);
        return analytics.dashboard(orgId);
    }
}
