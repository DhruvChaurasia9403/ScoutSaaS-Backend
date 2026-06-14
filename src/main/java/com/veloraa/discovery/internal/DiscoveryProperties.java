package com.veloraa.discovery.internal;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * Binds {@code veloraa.discovery.*}. Controls the economics and fairness of a
 * discovery run.
 *
 * <ul>
 *   <li>{@code searchCost} - credits held per run (refunded if the run adds no new
 *       leads to the org), so the upstream Overpass/Nominatim budget is protected
 *       and search can't be spammed for free.</li>
 *   <li>{@code resultsPerRun} - the hard cap on how many new leads a single run
 *       attaches to an org. 20 keeps each run cheap, scannable, and repeatable.</li>
 *   <li>{@code maxOrgsPerLead} - the anti-spam ceiling: a given business is never
 *       handed to more than this many organizations, so the shared pool is spread
 *       out and no single business gets flooded with outreach.</li>
 * </ul>
 */
@ConfigurationProperties(prefix = "veloraa.discovery")
public class DiscoveryProperties {

    private int searchCost = 2;
    private int resultsPerRun = 20;
    private int maxOrgsPerLead = 3;
    /**
     * After a run for a given (org, city, niches) returns no NEW leads, that org's
     * repeat of the same query is short-circuited (no upstream call, no charge) until
     * this elapses. Stops an exhausted query from being looped to hammer the free
     * external source. Set to zero/negative to disable.
     */
    private Duration emptyCooldown = Duration.ofMinutes(10);

    public int getSearchCost() {
        return searchCost;
    }

    public void setSearchCost(int searchCost) {
        this.searchCost = searchCost;
    }

    public int getResultsPerRun() {
        return resultsPerRun;
    }

    public void setResultsPerRun(int resultsPerRun) {
        this.resultsPerRun = resultsPerRun;
    }

    public int getMaxOrgsPerLead() {
        return maxOrgsPerLead;
    }

    public void setMaxOrgsPerLead(int maxOrgsPerLead) {
        this.maxOrgsPerLead = maxOrgsPerLead;
    }

    public Duration getEmptyCooldown() {
        return emptyCooldown;
    }

    public void setEmptyCooldown(Duration emptyCooldown) {
        this.emptyCooldown = emptyCooldown;
    }
}
