package com.veloraa.credit.internal;

import org.springframework.data.jpa.repository.JpaRepository;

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
}
