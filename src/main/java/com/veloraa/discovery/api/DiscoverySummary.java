package com.veloraa.discovery.api;

/**
 * Outcome of a discovery run.
 *
 * @param found          businesses returned by the source for this search
 * @param newGlobalLeads businesses new to the global pool (the rest were already known)
 * @param addedToOrg     leads newly added to this organization's working set
 */
public record DiscoverySummary(int found, int newGlobalLeads, int addedToOrg) {
}
