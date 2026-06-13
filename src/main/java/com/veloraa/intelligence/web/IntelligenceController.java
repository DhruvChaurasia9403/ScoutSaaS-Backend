package com.veloraa.intelligence.web;

import com.veloraa.auth.api.AuthPrincipal;
import com.veloraa.intelligence.api.AnalysisView;
import com.veloraa.intelligence.api.IntelligenceFacade;
import com.veloraa.org.api.OrgAccessFacade;
import com.veloraa.org.api.OrgRole;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** AI analysis of a lead. POST costs 1 credit; GET returns the latest analysis (204 if none). */
@RestController
@RequestMapping("/api/v1/orgs/{orgId}/leads/{orgLeadId}")
class IntelligenceController {

    private final IntelligenceFacade intelligence;
    private final OrgAccessFacade orgAccess;

    IntelligenceController(IntelligenceFacade intelligence, OrgAccessFacade orgAccess) {
        this.intelligence = intelligence;
        this.orgAccess = orgAccess;
    }

    @PostMapping("/analyze")
    AnalysisView analyze(@PathVariable UUID orgId,
                         @PathVariable UUID orgLeadId,
                         @AuthenticationPrincipal AuthPrincipal principal) {
        orgAccess.require(orgId, principal.userId(), OrgRole.MEMBER);
        return intelligence.analyze(orgId, orgLeadId, principal.userId());
    }

    @GetMapping("/analysis")
    ResponseEntity<AnalysisView> analysis(@PathVariable UUID orgId,
                                          @PathVariable UUID orgLeadId,
                                          @AuthenticationPrincipal AuthPrincipal principal) {
        orgAccess.require(orgId, principal.userId(), OrgRole.MEMBER);
        return intelligence.latestAnalysis(orgId, orgLeadId)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }
}
