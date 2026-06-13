package com.veloraa.credit.internal;

/** Kind of movement recorded in the append-only credit ledger. */
enum LedgerType {
    /** Credits added to the wallet (creates a lot). Positive amount. */
    GRANT,
    /** Credits reserved for a pending operation. Negative amount; carries a hold_status. */
    HOLD,
    /** A hold finalized as spent. Zero net amount (the decrement happened at HOLD time). */
    CAPTURE,
    /** A hold returned to its lots. Positive amount. */
    RELEASE,
    /** Expired credits swept from a lot. Negative amount. */
    EXPIRE,
    /** Manual admin adjustment, positive or negative. */
    ADMIN_ADJUST
}
