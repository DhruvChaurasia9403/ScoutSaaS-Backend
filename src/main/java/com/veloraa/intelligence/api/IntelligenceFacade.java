package com.veloraa.intelligence.api;

import java.util.Optional;
import java.util.UUID;

/** Public entry point for AI lead analysis. */
public interface IntelligenceFacade {

    /**
     * Analyze a lead's digital presence. Costs 1 credit (held up front, captured on
     * success, refunded on failure). Throws {@code NOT_FOUND} if the lead isn't the
     * org's, {@code INSUFFICIENT_CREDITS} if the balance is too low.
     */
    AnalysisView analyze(UUID organizationId, UUID orgLeadId, UUID actorUserId);

    /** The most recent analysis for a lead, if any. */
    Optional<AnalysisView> latestAnalysis(UUID organizationId, UUID orgLeadId);

    /** Distinct leads that have at least one analysis in the org (for analytics). */
    long analyzedLeadCount(UUID organizationId);
}
