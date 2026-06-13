package com.veloraa.intelligence.internal;

/**
 * Deterministic, MEASURED facts about a lead's web presence. We compute these
 * ourselves so Gemini interprets facts rather than inventing them.
 */
record SiteSignals(
        boolean hasWebsite,
        boolean https,
        boolean reachable,
        boolean hasTitle,
        boolean hasMetaDescription,
        boolean hasViewport,
        boolean hasSchemaOrg,
        int pageWeightKb,
        boolean hasSocialLinks,
        String finalUrl,
        Integer httpStatus) {

    static SiteSignals noWebsite() {
        return new SiteSignals(false, false, false, false, false, false, false, 0, false, null, null);
    }
}
