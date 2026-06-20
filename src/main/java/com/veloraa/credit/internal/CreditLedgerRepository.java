package com.veloraa.credit.internal;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

interface CreditLedgerRepository extends JpaRepository<CreditLedgerEntry, UUID> {

    boolean existsByIdempotencyKey(String idempotencyKey);

    Optional<CreditLedgerEntry> findByIdempotencyKey(String idempotencyKey);

    long countByWalletIdAndType(UUID walletId, LedgerType type);

    /** Open holds older than the cutoff - candidates for the stale-hold reaper. */
    List<CreditLedgerEntry> findByTypeAndHoldStatusAndCreatedAtBefore(
            LedgerType type, HoldStatus holdStatus, Instant cutoff);

    /** Platform-wide credits consumed = captured holds (HOLD amounts are negative, so negate the sum). */
    @Query("select coalesce(-sum(e.amount), 0) from CreditLedgerEntry e "
            + "where e.type = com.veloraa.credit.internal.LedgerType.HOLD "
            + "and e.holdStatus = com.veloraa.credit.internal.HoldStatus.CAPTURED")
    long sumConsumedPlatform();

    /** Credits consumed per acting user within one wallet (captured holds, grouped by actor). */
    @Query("select e.actorUserId as actorId, -sum(e.amount) as used from CreditLedgerEntry e "
            + "where e.walletId = :walletId and e.actorUserId is not null "
            + "and e.type = com.veloraa.credit.internal.LedgerType.HOLD "
            + "and e.holdStatus = com.veloraa.credit.internal.HoldStatus.CAPTURED "
            + "group by e.actorUserId")
    List<ActorUsage> usageByActor(@Param("walletId") UUID walletId);

    /** Reserved-or-spent by one actor since a cutoff (HOLDs that aren't released) — for cap checks. */
    @Query("select coalesce(-sum(e.amount), 0) from CreditLedgerEntry e "
            + "where e.walletId = :walletId and e.actorUserId = :actorId "
            + "and e.type = com.veloraa.credit.internal.LedgerType.HOLD "
            + "and e.holdStatus <> com.veloraa.credit.internal.HoldStatus.RELEASED "
            + "and e.createdAt >= :since")
    long sumActorReservedSince(@Param("walletId") UUID walletId, @Param("actorId") UUID actorId,
                               @Param("since") Instant since);

    interface ActorUsage {
        UUID getActorId();

        long getUsed();
    }
}
