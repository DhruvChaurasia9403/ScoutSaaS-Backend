package com.veloraa.inbox.web;

import com.veloraa.auth.api.AuthPrincipal;
import com.veloraa.discovery.api.DiscoveryFacade;
import com.veloraa.discovery.api.LeadView;
import com.veloraa.inbox.api.ContactPolicyFacade;
import com.veloraa.inbox.api.ContactPolicyFacade.ContactStatus;
import com.veloraa.org.api.OrgAccessFacade;
import com.veloraa.org.api.OrgRole;
import com.veloraa.shared.error.AppException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** Whether this org may currently contact a lead (cross-org cooldown/cap), for the UI to surface. */
@RestController
@RequestMapping("/api/v1/orgs/{orgId}/leads/{orgLeadId}/contact-status")
class ContactPolicyController {

    private final ContactPolicyFacade contactPolicy;
    private final DiscoveryFacade discovery;
    private final OrgAccessFacade orgAccess;

    ContactPolicyController(ContactPolicyFacade contactPolicy, DiscoveryFacade discovery, OrgAccessFacade orgAccess) {
        this.contactPolicy = contactPolicy;
        this.discovery = discovery;
        this.orgAccess = orgAccess;
    }

    @GetMapping
    ContactStatus status(@PathVariable UUID orgId,
                         @PathVariable UUID orgLeadId,
                         @AuthenticationPrincipal AuthPrincipal principal) {
        orgAccess.require(orgId, principal.userId(), OrgRole.MEMBER);
        LeadView lead = discovery.getLead(orgId, orgLeadId)
                .orElseThrow(() -> AppException.notFound("Lead not found: " + orgLeadId));
        return contactPolicy.statusFor(lead.leadId(), orgId);
    }
}
