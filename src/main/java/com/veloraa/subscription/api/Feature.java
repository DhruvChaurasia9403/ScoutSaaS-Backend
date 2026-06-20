package com.veloraa.subscription.api;

/** Capabilities a plan can unlock (boolean gates, independent of the credit allowance). */
public enum Feature {
    /** Send outreach + follow-ups from the user's own Gmail (paid tiers only). */
    GMAIL_SEND,
    /** Automated Day 3/7/14 follow-up sequences. */
    FOLLOWUPS,
    /** Bulk auto-send campaigns. */
    BULK,
    /** Programmatic REST/MCP access via PATs. */
    API,
    /** White-label / multiple sending domains. */
    WHITE_LABEL,
    /** Team performance dashboard — per-member activity monitoring (Agency/Scale). */
    TEAM_ANALYTICS
}
