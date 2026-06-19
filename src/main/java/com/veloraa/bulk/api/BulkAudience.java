package com.veloraa.bulk.api;

import com.veloraa.discovery.api.LeadStage;

/**
 * Who an auto-send run targets. The sender always emails (via the user's Gmail), so a usable
 * email is mandatory and applied implicitly — these fields only NARROW the pool further and cap
 * how many go out in one run. Closed leads (WON/LOST) and leads we've already emailed are always
 * excluded, so a run only ever sends genuine first-touch outreach.
 *
 * @param stage      restrict to one pipeline stage, or null for any active stage
 * @param savedOnly  only starred/saved leads
 * @param hasPhone   true → only leads that also have a phone; null → don't care
 * @param hasWebsite true → only leads with a website (false → only those WITHOUT — the prime
 *                   "needs a site built" prospects); null → don't care
 * @param limit      max businesses to email this run (clamped to [1, maxBatch]); null → as many as eligible
 */
public record BulkAudience(
        LeadStage stage,
        boolean savedOnly,
        Boolean hasPhone,
        Boolean hasWebsite,
        Integer limit) {

    public static BulkAudience all() {
        return new BulkAudience(null, false, null, null, null);
    }
}
