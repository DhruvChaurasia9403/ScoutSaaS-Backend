package com.veloraa.credit.internal;

/** Lifecycle of a HOLD ledger entry. */
enum HoldStatus {
    /** Reserved, not yet finalized. */
    OPEN,
    /** Finalized as spent. */
    CAPTURED,
    /** Returned to lots. */
    RELEASED
}
