package com.veloraa.discovery.web;

import com.veloraa.auth.api.AuthPrincipal;
import com.veloraa.discovery.api.DiscoveryFacade;
import com.veloraa.discovery.api.DiscoveryRequest;
import com.veloraa.discovery.api.DiscoverySummary;
import com.veloraa.discovery.api.LeadStage;
import com.veloraa.discovery.api.LeadView;
import com.veloraa.org.api.OrgAccessFacade;
import com.veloraa.org.api.OrgRole;
import com.veloraa.shared.error.AppException;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** Org-scoped lead discovery and listing. Every action requires org membership. */
@RestController
@RequestMapping("/api/v1/orgs/{orgId}")
class DiscoveryController {

    private final DiscoveryFacade discovery;
    private final OrgAccessFacade orgAccess;

    DiscoveryController(DiscoveryFacade discovery, OrgAccessFacade orgAccess) {
        this.discovery = discovery;
        this.orgAccess = orgAccess;
    }

    @PostMapping("/discoveries")
    DiscoverySummary discover(@PathVariable UUID orgId,
                              @Valid @RequestBody DiscoveryRequest request,
                              @AuthenticationPrincipal AuthPrincipal principal) {
        orgAccess.require(orgId, principal.userId(), OrgRole.MEMBER);
        return discovery.discover(orgId, request);
    }

    @GetMapping("/leads")
    List<LeadView> leads(@PathVariable UUID orgId,
                         @RequestParam(required = false) LeadStage stage,
                         @AuthenticationPrincipal AuthPrincipal principal) {
        orgAccess.require(orgId, principal.userId(), OrgRole.MEMBER);
        return discovery.listLeads(orgId, stage);
    }

    @GetMapping("/leads/{orgLeadId}")
    LeadView lead(@PathVariable UUID orgId,
                  @PathVariable UUID orgLeadId,
                  @AuthenticationPrincipal AuthPrincipal principal) {
        orgAccess.require(orgId, principal.userId(), OrgRole.MEMBER);
        return discovery.getLead(orgId, orgLeadId)
                .orElseThrow(() -> AppException.notFound("Lead not found: " + orgLeadId));
    }
}
