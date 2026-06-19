package com.veloraa.discovery.web;

import com.veloraa.auth.api.AuthPrincipal;
import com.veloraa.discovery.api.DiscoveryFacade;
import com.veloraa.discovery.api.DiscoveryRequest;
import com.veloraa.discovery.api.DiscoverySummary;
import com.veloraa.discovery.api.LeadDeleteScope;
import com.veloraa.discovery.api.LeadFilter;
import com.veloraa.discovery.api.LeadPage;
import com.veloraa.discovery.api.LeadStage;
import com.veloraa.discovery.api.LeadView;
import com.veloraa.org.api.OrgAccessFacade;
import com.veloraa.org.api.OrgRole;
import com.veloraa.shared.error.AppException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Org-scoped lead discovery and listing. Every action requires org membership. */
@RestController
@RequestMapping("/api/v1/orgs/{orgId}")
class DiscoveryController {

    /** Hard ceiling on ids accepted by one bulk-delete (caps the SQL IN-list size). */
    private static final int MAX_BULK_DELETE_IDS = 500;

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
    LeadPage leads(@PathVariable UUID orgId,
                   @RequestParam(required = false) LeadStage stage,
                   @RequestParam(required = false) String niche,
                   @RequestParam(required = false) Boolean hasEmail,
                   @RequestParam(required = false) Boolean hasPhone,
                   @RequestParam(required = false) Boolean hasWebsite,
                   @RequestParam(required = false) String city,
                   @RequestParam(required = false) Boolean saved,
                   @RequestParam(defaultValue = "0") int page,
                   @RequestParam(defaultValue = "20") int size,
                   @AuthenticationPrincipal AuthPrincipal principal) {
        orgAccess.require(orgId, principal.userId(), OrgRole.MEMBER);
        LeadFilter filter = new LeadFilter(stage, niche, hasEmail, hasPhone, hasWebsite, city, saved);
        return discovery.listLeads(orgId, filter, page, size);
    }

    @GetMapping("/leads/{orgLeadId}")
    LeadView lead(@PathVariable UUID orgId,
                  @PathVariable UUID orgLeadId,
                  @AuthenticationPrincipal AuthPrincipal principal) {
        orgAccess.require(orgId, principal.userId(), OrgRole.MEMBER);
        return discovery.getLead(orgId, orgLeadId)
                .orElseThrow(() -> AppException.notFound("Lead not found: " + orgLeadId));
    }

    /** Star/unstar a lead into the org's Saved bucket; returns the updated lead. */
    @PutMapping("/leads/{orgLeadId}/saved")
    LeadView setSaved(@PathVariable UUID orgId,
                      @PathVariable UUID orgLeadId,
                      @RequestBody SavedRequest body,
                      @AuthenticationPrincipal AuthPrincipal principal) {
        orgAccess.require(orgId, principal.userId(), OrgRole.MEMBER);
        discovery.setSaved(orgId, orgLeadId, body.saved());
        return discovery.getLead(orgId, orgLeadId)
                .orElseThrow(() -> AppException.notFound("Lead not found: " + orgLeadId));
    }

    /** Remove a lead from the org's roster (frees a slot toward the plan's roster cap). */
    @DeleteMapping("/leads/{orgLeadId}")
    void removeLead(@PathVariable UUID orgId,
                    @PathVariable UUID orgLeadId,
                    @AuthenticationPrincipal AuthPrincipal principal) {
        orgAccess.require(orgId, principal.userId(), OrgRole.MEMBER);
        discovery.removeLead(orgId, orgLeadId);
    }

    /**
     * Bulk-remove roster leads: {@code scope} = SELECTED (with {@code ids}), ALL, or UNSAVED.
     * Returns {@code {removed: n}} for the toast. Membership-gated like every roster action.
     */
    @PostMapping("/leads/bulk-delete")
    Map<String, Integer> bulkDelete(@PathVariable UUID orgId,
                                    @Valid @RequestBody BulkDeleteRequest body,
                                    @AuthenticationPrincipal AuthPrincipal principal) {
        orgAccess.require(orgId, principal.userId(), OrgRole.MEMBER);
        LeadDeleteScope scope = body.scope() == null ? LeadDeleteScope.SELECTED : body.scope();
        int removed = discovery.removeLeads(orgId, scope, body.ids());
        return Map.of("removed", removed);
    }

    /** The org's Saved bucket — a numbered page of starred leads, newest-saved first. */
    @GetMapping("/saved-leads")
    LeadPage savedLeads(@PathVariable UUID orgId,
                        @RequestParam(defaultValue = "0") int page,
                        @RequestParam(defaultValue = "20") int size,
                        @AuthenticationPrincipal AuthPrincipal principal) {
        orgAccess.require(orgId, principal.userId(), OrgRole.MEMBER);
        return discovery.listSavedLeads(orgId, page, size);
    }

    /** Body for the star/unstar endpoint. */
    record SavedRequest(boolean saved) {
    }

    /**
     * Body for the bulk-delete endpoint. {@code ids} is only read when {@code scope=SELECTED};
     * it is hard-capped so a request can't fan a single SQL DELETE out to an unbounded IN-list.
     */
    record BulkDeleteRequest(LeadDeleteScope scope,
                             @Size(max = MAX_BULK_DELETE_IDS, message = "Select at most " + MAX_BULK_DELETE_IDS + " leads at once.")
                             List<UUID> ids) {
    }
}
