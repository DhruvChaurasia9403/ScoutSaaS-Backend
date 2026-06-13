package com.veloraa.analytics.api;

import java.util.Map;

/** The org's analytics dashboard: funnel, pipeline-by-stage, proposal totals, and credit balance. */
public record DashboardView(
        FunnelView funnel,
        Map<String, Long> pipelineByStage,
        ProposalSummary proposals,
        long creditBalance) {
}
