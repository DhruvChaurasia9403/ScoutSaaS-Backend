package com.veloraa.discovery.api;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Public entry point for lead discovery and querying. */
public interface DiscoveryFacade {

    /** Search the source for businesses, merge into the global pool, and add them to the org. */
    DiscoverySummary discover(UUID organizationId, DiscoveryRequest request);

    /** The organization's leads, optionally filtered by pipeline stage. */
    List<LeadView> listLeads(UUID organizationId, LeadStage stageFilter);

    Optional<LeadView> getLead(UUID organizationId, UUID orgLeadId);

    /**
     * Persist a new pipeline stage on the org's lead. Transition legality is the
     * CRM module's concern; this just writes the value.
     */
    void updateStage(UUID organizationId, UUID orgLeadId, LeadStage stage);

    /** Lead totals + per-stage breakdown for the org (for analytics). */
    LeadStats leadStats(UUID organizationId);
}
