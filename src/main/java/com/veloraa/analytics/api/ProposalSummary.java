package com.veloraa.analytics.api;

/** Proposal totals shown on the dashboard. */
public record ProposalSummary(long total, long sent, long accepted) {
}
