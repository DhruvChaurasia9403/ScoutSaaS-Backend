package com.veloraa.proposal.web;

import com.veloraa.auth.api.AuthPrincipal;
import com.veloraa.org.api.OrgAccessFacade;
import com.veloraa.org.api.OrgRole;
import com.veloraa.proposal.api.ProposalContent;
import com.veloraa.proposal.api.ProposalFacade;
import com.veloraa.proposal.api.ProposalStatus;
import com.veloraa.proposal.api.ProposalView;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** Generate, edit, share, and track proposals for a lead. */
@RestController
@RequestMapping("/api/v1/orgs/{orgId}")
class ProposalController {

    private final ProposalFacade proposals;
    private final OrgAccessFacade orgAccess;

    ProposalController(ProposalFacade proposals, OrgAccessFacade orgAccess) {
        this.proposals = proposals;
        this.orgAccess = orgAccess;
    }

    @PostMapping("/leads/{orgLeadId}/proposals")
    ProposalView generate(@PathVariable UUID orgId,
                          @PathVariable UUID orgLeadId,
                          @AuthenticationPrincipal AuthPrincipal principal) {
        orgAccess.require(orgId, principal.userId(), OrgRole.MEMBER);
        return proposals.generate(orgId, orgLeadId, principal.userId());
    }

    @GetMapping("/leads/{orgLeadId}/proposals")
    List<ProposalView> list(@PathVariable UUID orgId,
                            @PathVariable UUID orgLeadId,
                            @AuthenticationPrincipal AuthPrincipal principal) {
        orgAccess.require(orgId, principal.userId(), OrgRole.MEMBER);
        return proposals.list(orgId, orgLeadId);
    }

    @PutMapping("/proposals/{proposalId}")
    ProposalView update(@PathVariable UUID orgId,
                        @PathVariable UUID proposalId,
                        @RequestBody UpdateProposalRequest request,
                        @AuthenticationPrincipal AuthPrincipal principal) {
        orgAccess.require(orgId, principal.userId(), OrgRole.MEMBER);
        return proposals.update(orgId, proposalId, request.title(), request.content(),
                request.priceMinor(), request.currency());
    }

    @PostMapping("/proposals/{proposalId}/share")
    ProposalView share(@PathVariable UUID orgId,
                       @PathVariable UUID proposalId,
                       @AuthenticationPrincipal AuthPrincipal principal) {
        orgAccess.require(orgId, principal.userId(), OrgRole.MEMBER);
        return proposals.share(orgId, proposalId);
    }

    @PostMapping("/proposals/{proposalId}/status")
    ProposalView setStatus(@PathVariable UUID orgId,
                           @PathVariable UUID proposalId,
                           @RequestBody StatusRequest request,
                           @AuthenticationPrincipal AuthPrincipal principal) {
        orgAccess.require(orgId, principal.userId(), OrgRole.MEMBER);
        return proposals.setStatus(orgId, proposalId, request.status());
    }

    record UpdateProposalRequest(String title, ProposalContent content, long priceMinor, String currency) {
    }

    record StatusRequest(ProposalStatus status) {
    }
}
