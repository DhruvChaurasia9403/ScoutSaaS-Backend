package com.veloraa.credit.internal;

import java.util.UUID;

/**
 * Records that {@code amount} credits of a ledger movement came from (or went back
 * to) a specific lot. Stored as a JSON array on the ledger row so a RELEASE can
 * return credits to the exact lots a HOLD consumed.
 */
record LotAllocation(UUID lotId, int amount) {
}
