package com.veloraa.credit.api;

import java.time.Instant;
import java.util.UUID;

/**
 * The only entry point other modules use to touch credits. The credit module is
 * the sole owner of balances; nothing else may read or write the wallet, lots, or
 * ledger directly.
 *
 * <p>Spending is two-phase: {@link #hold} reserves credits up front (so async work
 * can't double-spend), then exactly one of {@link #capture} (work succeeded - keep
 * the charge) or {@link #release} (work failed - give them back) finalizes it. A
 * user is never charged for failed work.
 */
public interface CreditFacade {

    /**
     * Spendable balance for an org: the sum of remaining credits across all
     * non-expired lots. This is the source of truth for "can they afford it".
     */
    int balance(UUID organizationId);

    /**
     * Issue a new credit lot to an org (welcome bonus, purchase, subscription
     * cycle, admin top-up). If {@code idempotencyKey} is non-null and a ledger
     * entry already used it, this is a no-op - safe to retry.
     */
    void grant(UUID organizationId, int amount, CreditSource source, UUID sourceRef,
               Instant expiresAt, String idempotencyKey);

    /**
     * Reserve {@code amount} credits for a pending operation, consuming lots FIFO
     * by soonest expiry. Returns the hold id (a ledger entry id) for later
     * capture/release. Throws an {@code INSUFFICIENT_CREDITS} {@code AppException}
     * if the balance is too low. Idempotent when {@code idempotencyKey} is given.
     */
    UUID hold(UUID organizationId, int amount, String referenceType, UUID referenceId,
              String idempotencyKey);

    /** Finalize a hold as spent (operation succeeded). Idempotent. */
    void capture(UUID holdId);

    /** Return a hold's credits to the exact lots they came from (operation failed). Idempotent. */
    void release(UUID holdId);

    /**
     * Platform-admin manual adjustment. Positive creates an ADMIN lot; negative
     * deducts FIFO. A non-blank {@code reason} is required and recorded on the ledger.
     */
    void adminAdjust(UUID organizationId, int amount, String reason, UUID actorUserId);
}
