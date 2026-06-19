package com.veloraa.acquisition.api;

/** Lifecycle of an outreach draft. */
public enum OutreachStatus {
    DRAFT,
    SENT,
    FAILED,
    REPLIED,
    /** Sent, but the recipient's mail server rejected delivery (e.g. address or domain not found). */
    BOUNCED
}
