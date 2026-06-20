package com.veloraa.credit.api;

import java.time.Instant;
import java.util.Map;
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

    /**
     * Same as {@link #hold}, but records WHICH member is spending (powers per-member usage stats and
     * enforces that member's credit cap, if their workspace owner set one). Throws
     * {@code FORBIDDEN} if the member is over their cap.
     */
    UUID hold(UUID organizationId, int amount, String referenceType, UUID referenceId,
              String idempotencyKey, UUID actorUserId);

    /** Finalize a hold as spent (operation succeeded). Idempotent. */
    void capture(UUID holdId);

    /** Return a hold's credits to the exact lots they came from (operation failed). Idempotent. */
    void release(UUID holdId);

    /**
     * Platform-admin manual adjustment. Positive creates an ADMIN lot; negative
     * deducts FIFO. A non-blank {@code reason} is required and recorded on the ledger.
     */
    void adminAdjust(UUID organizationId, int amount, String reason, UUID actorUserId);

    /** Platform-wide credit totals for the admin monitor: bought, used, and still outstanding. */
    PlatformCreditStats platformCreditStats();

    /** Credits CONSUMED (captured holds) by each acting user within an org — for team performance. */
    Map<UUID, Long> creditsUsedByActor(UUID organizationId);

    /**
     * Set a member's rolling-30-day credit cap within an org (Agency/Scale team control). A null or
     * non-positive value clears the cap (unlimited). Caps gate AI spends (analyze/outreach/proposal).
     */
    void setMemberCap(UUID organizationId, UUID userId, Integer monthlyCap);

    /** Each capped member's current cap within an org (uncapped members are absent). */
    Map<UUID, Integer> memberCaps(UUID organizationId);

    /**
     * @param purchased   credits ever bought via packs (lot source = PURCHASE)
     * @param consumed    credits spent on operations (captured holds) across the platform
     * @param outstanding credits currently live (sum of remaining across all lots)
     */
    record PlatformCreditStats(long purchased, long consumed, long outstanding) {
    }
}
