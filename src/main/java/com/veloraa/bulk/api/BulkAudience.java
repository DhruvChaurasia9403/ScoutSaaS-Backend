package com.veloraa.bulk.api;

import com.veloraa.discovery.api.LeadStage;

/**
 * Who an auto-send run targets. Auto-send only ever AUTO-sends email (via the user's Gmail), so a
 * usable email is mandatory and applied implicitly: leads with a phone but no email are skipped (the
 * user reaches those by phone/WhatsApp from the roster). Closed leads (WON/LOST) and leads we've
 * already emailed are always excluded too, so a run only sends genuine first-touch outreach.
 *
 * @param stage      restrict to one pipeline stage, or null for any active stage (not exposed in the UI)
 * @param saved      true → saved/starred only; false → not-saved only; null → all leads
 * @param hasWebsite true → only leads with a website; false → only those WITHOUT (the prime
 *                   "needs a site built" prospects); null → any
 * @param limit      max businesses to email this run (clamped to [1, maxBatch]); null → as many as eligible
 */
public record BulkAudience(
        LeadStage stage,
        Boolean saved,
        Boolean hasWebsite,
        Integer limit) {

    public static BulkAudience all() {
        return new BulkAudience(null, null, null, null);
    }
}
