package com.veloraa.bulk.api;

/**
 * Pre-flight summary for the confirm dialog. Beyond how many leads will be emailed, it breaks
 * down the audience so a "0 to send" result is never a mystery (e.g. "all of them are missing an
 * email" or "all already emailed").
 *
 * @param eligible         leads we'll actually email this run = min(matching, limit)
 * @param matching         the full sendable pool that matches the audience (email + not yet emailed
 *                         + still open), BEFORE the limit is applied
 * @param limit            the effective per-run cap applied to {@code matching} to get {@code eligible}
 * @param estimatedCredits rough credit cost for the eligible leads
 * @param gmailConnected   whether the user's Gmail is linked (required to send)
 * @param balance          the org's current credit balance
 * @param withoutEmail     leads matching the other filters but skipped because they have no email
 * @param alreadyEmailed   leads matching the filters but skipped because we already emailed them
 */
public record BulkPreview(
        int eligible,
        int matching,
        int limit,
        int estimatedCredits,
        boolean gmailConnected,
        int balance,
        int withoutEmail,
        int alreadyEmailed) {
}
