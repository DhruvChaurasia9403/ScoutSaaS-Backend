package com.veloraa.credit.api;

/**
 * Where a credit lot came from. Determines default expiry policy (set by the
 * caller) and is surfaced in the ledger and the user's credit history.
 */
public enum CreditSource {
    /** One-time welcome grant on signup (short expiry, e.g. 30 days). */
    SIGNUP_BONUS,
    /** Bought via a one-time credit pack (e.g. 12-month expiry). */
    PURCHASE,
    /** Granted by a subscription's monthly cycle. */
    SUBSCRIPTION,
    /** Manual platform-admin adjustment (reason required, audited). */
    ADMIN,
    /** Earned by referring a new user, or the bonus given to a referred user. */
    REFERRAL
}
