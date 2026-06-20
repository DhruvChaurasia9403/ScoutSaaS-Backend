package com.veloraa.alerts.api;

/**
 * Buckets the notification feed. What a user RECEIVES is decided when an alert is created
 * (by role + the org's plan), so the panel can stay purely data-driven: it shows a tab only
 * for categories the user actually has.
 */
public enum AlertCategory {
    /** Personal account events: credits granted, plan changed, renewal reminders. */
    ACCOUNT,
    /** Outreach activity (senders only): auto-send finished, replies, bounces. */
    OUTREACH,
    /** Team/workspace events (multi-seat orgs): invites, members, roles. */
    TEAM,
    /** Money: purchases, payment failures, low credits. */
    BILLING,
    /** Platform-operator events — only ever delivered to ADMIN users. */
    PLATFORM
}
