package com.veloraa.discovery.api;

/**
 * Discovery economics the SPA needs to set expectations before a run: how many
 * credits a search costs and how many leads a run can return.
 */
public record DiscoveryConfigView(int searchCost, int resultsPerRun, int maxOrgsPerLead) {
}
