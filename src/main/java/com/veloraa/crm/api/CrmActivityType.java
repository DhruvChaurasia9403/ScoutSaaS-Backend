package com.veloraa.crm.api;

/** Kind of timeline activity recorded against a lead. */
public enum CrmActivityType {
    STAGE_CHANGED,
    NOTE_ADDED,
    REPLY_RECEIVED,
    /** An outreach email to this lead bounced (address/domain not found). */
    BOUNCED
}
