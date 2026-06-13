package com.veloraa.acquisition.api;

/** Outreach send/reply rollup for an org. {@code contactedLeads} = distinct leads emailed at least once. */
public record OutreachStats(long sent, long replied, long contactedLeads) {
}
