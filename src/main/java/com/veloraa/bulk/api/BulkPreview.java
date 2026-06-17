package com.veloraa.bulk.api;

/**
 * Pre-flight summary for the confirm dialog. Beyond how many leads are sendable, it
 * breaks down WHY the rest aren't — so a "0 to send" result is never a mystery
 * (e.g. "all of them are missing an email" or "all already emailed").
 *
 * @param eligible         leads we'll actually email (have an email + not yet emailed), capped at the batch max
 * @param estimatedCredits rough credit cost for the eligible leads
 * @param gmailConnected   whether the user's Gmail is linked (required to send)
 * @param balance          the org's current credit balance
 * @param withoutEmail     leads in scope skipped because they have no email address
 * @param alreadyEmailed   leads in scope skipped because we already have an outreach thread for them
 */
public record BulkPreview(
        int eligible,
        int estimatedCredits,
        boolean gmailConnected,
        int balance,
        int withoutEmail,
        int alreadyEmailed) {
}
