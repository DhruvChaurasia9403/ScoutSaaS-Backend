package com.veloraa.discovery.api;

import com.veloraa.shared.geo.GeoBucket;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Public entry point for lead discovery and querying. */
public interface DiscoveryFacade {

    /** Search the source for businesses, merge into the global pool, and add them to the org. */
    DiscoverySummary discover(UUID organizationId, DiscoveryRequest request);

    /** Discovery economics (search cost, page size) for the UI. */
    DiscoveryConfigView config();

    /** The organization's leads, optionally filtered by pipeline stage (unpaged - internal/MCP use). */
    List<LeadView> listLeads(UUID organizationId, LeadStage stageFilter);

    /**
     * A numbered page of the organization's leads, optionally filtered by pipeline
     * stage and/or niche key. Backs the roster UI's "20 at a time" view.
     */
    LeadPage listLeads(UUID organizationId, LeadStage stageFilter, String nicheKey, int page, int size);

    /** Star/unstar a lead into the organization's Saved bucket (the wishlist). */
    void setSaved(UUID organizationId, UUID orgLeadId, boolean saved);

    /** A numbered page of the organization's saved (starred) leads, newest-saved first. */
    LeadPage listSavedLeads(UUID organizationId, int page, int size);

    /** Resolve a set of the org's leads by their org-lead ids (for cross-module views like the inbox). */
    List<LeadView> listLeadsByIds(UUID organizationId, Collection<UUID> orgLeadIds);

    Optional<LeadView> getLead(UUID organizationId, UUID orgLeadId);

    /** Remove a lead from the org's roster (deletes the org_lead; cascades its analysis/outreach/etc.). */
    void removeLead(UUID organizationId, UUID orgLeadId);

    /**
     * Persist a new pipeline stage on the org's lead. Transition legality is the
     * CRM module's concern; this just writes the value.
     */
    void updateStage(UUID organizationId, UUID orgLeadId, LeadStage stage);

    /** Lead totals + per-stage breakdown for the org (for analytics). */
    LeadStats leadStats(UUID organizationId);

    /** Platform-wide discovered-business locations, bucketed for the admin globe (admin use). */
    List<GeoBucket> leadGeoDistribution(int limit);
}
