package com.veloraa.discovery.api;

/**
 * Optional filters for the roster listing. Every field is nullable; a null field
 * means "don't filter on this". The contact flags filter on whether the underlying
 * business actually carries that channel (a non-blank email / phone / website).
 *
 * @param stage      pipeline stage, or null for all stages
 * @param niche      niche key (maps to OSM categories), or null/blank for all niches
 * @param hasEmail   true → only leads with an email; false → only without; null → either
 * @param hasPhone   true → only leads with a phone; false → only without; null → either
 * @param hasWebsite true → only leads with a website; false → only without; null → either
 * @param city       case-insensitive exact city match, or null/blank for any city
 * @param saved      true → only starred/saved leads; false → only un-saved; null → either
 */
public record LeadFilter(
        LeadStage stage,
        String niche,
        Boolean hasEmail,
        Boolean hasPhone,
        Boolean hasWebsite,
        String city,
        Boolean saved) {

    /** Convenience: a filter that only narrows by stage (used by the bulk sender). */
    public static LeadFilter ofStage(LeadStage stage) {
        return new LeadFilter(stage, null, null, null, null, null, null);
    }
}
