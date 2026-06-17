package com.veloraa.discovery.api;

/** What a bulk roster-delete should target. */
public enum LeadDeleteScope {
    /** Only the leads whose ids are supplied. */
    SELECTED,
    /** Every lead the org holds. */
    ALL,
    /** Every lead that is NOT starred into the Saved bucket (keeps the shortlist). */
    UNSAVED
}
