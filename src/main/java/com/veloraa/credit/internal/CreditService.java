package com.veloraa.credit.internal;

import com.veloraa.credit.api.CreditFacade;
import com.veloraa.credit.api.CreditSource;
import com.veloraa.shared.error.AppException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * The credit engine. Every public method runs in one transaction; any method that
 * mutates a balance first takes the wallet's pessimistic lock
 * ({@link CreditWalletRepository#lockByOrganizationId}), so all spending against a
 * given wallet is serialized and can never double-spend or drive a lot negative.
 */
@Service
class CreditService implements CreditFacade {

    /** Per-member caps measure a rolling window so they reset naturally (no period bookkeeping). */
    private static final int CAP_WINDOW_DAYS = 30;

    private final CreditWalletRepository wallets;
    private final CreditLotRepository lots;
    private final CreditLedgerRepository ledger;
    private final MemberCreditCapRepository memberCaps;

    CreditService(CreditWalletRepository wallets, CreditLotRepository lots, CreditLedgerRepository ledger,
                  MemberCreditCapRepository memberCaps) {
        this.wallets = wallets;
        this.lots = lots;
        this.ledger = ledger;
        this.memberCaps = memberCaps;
    }

    @Override
    @Transactional(readOnly = true)
    public int balance(UUID organizationId) {
        return wallets.findByOrganizationId(organizationId)
                .map(w -> lots.sumSpendable(w.getId(), Instant.now()))
                .orElse(0);
    }

    @Override
    @Transactional
    public void grant(UUID organizationId, int amount, CreditSource source, UUID sourceRef,
                      Instant expiresAt, String idempotencyKey) {
        if (amount <= 0) {
            throw AppException.validation("Grant amount must be positive.");
        }
        if (expiresAt == null) {
            throw AppException.validation("Grant expiry is required.");
        }
        if (idempotencyKey != null && ledger.existsByIdempotencyKey(idempotencyKey)) {
            return; // already granted - safe to retry
        }
        CreditWallet wallet = lockOrCreateWallet(organizationId);
        CreditLot lot = new CreditLot(wallet.getId(), amount, source, sourceRef, expiresAt);
        lots.save(lot);
        ledger.save(CreditLedgerEntry.grant(wallet.getId(), amount, source, sourceRef, idempotencyKey,
                List.of(new LotAllocation(lot.getId(), amount))));
        wallet.addToCachedBalance(amount);
    }

    @Override
    @Transactional
    public UUID hold(UUID organizationId, int amount, String referenceType, UUID referenceId,
                     String idempotencyKey) {
        return hold(organizationId, amount, referenceType, referenceId, idempotencyKey, null);
    }

    @Override
    @Transactional
    public UUID hold(UUID organizationId, int amount, String referenceType, UUID referenceId,
                     String idempotencyKey, UUID actorUserId) {
        if (amount <= 0) {
            throw AppException.validation("Hold amount must be positive.");
        }
        if (idempotencyKey != null) {
            Optional<CreditLedgerEntry> existing = ledger.findByIdempotencyKey(idempotencyKey);
            if (existing.isPresent()) {
                return existing.get().getId(); // idempotent replay - do not charge twice
            }
        }
        CreditWallet wallet = wallets.lockByOrganizationId(organizationId)
                .orElseThrow(() -> AppException.insufficientCredits(amount, 0));

        enforceMemberCap(organizationId, wallet.getId(), actorUserId, amount);

        List<LotAllocation> allocations = allocateFifo(wallet.getId(), amount);
        CreditLedgerEntry hold = CreditLedgerEntry.hold(
                wallet.getId(), amount, referenceType, referenceId, idempotencyKey, actorUserId, allocations);
        ledger.save(hold);
        wallet.addToCachedBalance(-amount);
        return hold.getId();
    }

    /** Block the spend if this member would exceed their owner-set rolling-30-day cap. */
    private void enforceMemberCap(UUID organizationId, UUID walletId, UUID actorUserId, int amount) {
        if (actorUserId == null) {
            return; // org-level / system spend — no per-member cap
        }
        memberCaps.findByOrganizationIdAndUserId(organizationId, actorUserId).ifPresent(cap -> {
            if (cap.getMonthlyCap() <= 0) {
                return; // 0 = unlimited
            }
            Instant since = Instant.now().minus(CAP_WINDOW_DAYS, ChronoUnit.DAYS);
            long used = ledger.sumActorReservedSince(walletId, actorUserId, since);
            if (used + amount > cap.getMonthlyCap()) {
                throw AppException.forbidden("You've reached your team credit limit ("
                        + cap.getMonthlyCap() + "/30 days). Ask your workspace owner to raise it.");
            }
        });
    }

    @Override
    @Transactional
    public void capture(UUID holdId) {
        CreditLedgerEntry hold = requireHold(holdId);
        if (hold.getHoldStatus() == HoldStatus.CAPTURED) {
            return; // idempotent
        }
        if (hold.getHoldStatus() == HoldStatus.RELEASED) {
            throw AppException.conflict("Cannot capture a hold that was already released.");
        }
        hold.markCaptured();
        ledger.save(CreditLedgerEntry.capture(hold));
        // Lots were decremented and the cached balance reduced at HOLD time: nothing else to do.
    }

    @Override
    @Transactional
    public void release(UUID holdId) {
        CreditLedgerEntry hold = requireHold(holdId);
        if (hold.getHoldStatus() == HoldStatus.RELEASED) {
            return; // idempotent
        }
        if (hold.getHoldStatus() == HoldStatus.CAPTURED) {
            throw AppException.conflict("Cannot release a hold that was already captured.");
        }
        CreditWallet wallet = wallets.lockById(hold.getWalletId())
                .orElseThrow(() -> AppException.notFound("Wallet not found for hold " + holdId));
        int restored = 0;
        for (LotAllocation allocation : hold.getLotAllocations()) {
            lots.findById(allocation.lotId()).ifPresent(lot -> lot.restore(allocation.amount()));
            restored += allocation.amount();
        }
        hold.markReleased();
        ledger.save(CreditLedgerEntry.release(hold, restored));
        wallet.addToCachedBalance(restored);
    }

    @Override
    @Transactional
    public void adminAdjust(UUID organizationId, int amount, String reason, UUID actorUserId) {
        if (amount == 0) {
            throw AppException.validation("Adjustment amount must be non-zero.");
        }
        if (reason == null || reason.isBlank()) {
            throw AppException.validation("A reason is required for credit adjustments.");
        }
        CreditWallet wallet = lockOrCreateWallet(organizationId);
        if (amount > 0) {
            Instant expiry = Instant.now().plus(365, ChronoUnit.DAYS);
            CreditLot lot = new CreditLot(wallet.getId(), amount, CreditSource.ADMIN, null, expiry);
            lots.save(lot);
            ledger.save(CreditLedgerEntry.adminAdjust(wallet.getId(), amount, reason, actorUserId,
                    List.of(new LotAllocation(lot.getId(), amount))));
            wallet.addToCachedBalance(amount);
        } else {
            List<LotAllocation> allocations = allocateFifo(wallet.getId(), -amount);
            ledger.save(CreditLedgerEntry.adminAdjust(wallet.getId(), amount, reason, actorUserId, allocations));
            wallet.addToCachedBalance(amount); // amount is negative
        }
    }

    @Override
    @Transactional(readOnly = true)
    public CreditFacade.PlatformCreditStats platformCreditStats() {
        return new CreditFacade.PlatformCreditStats(
                lots.sumAmountBySource(CreditSource.PURCHASE),
                ledger.sumConsumedPlatform(),
                lots.sumRemainingPlatform());
    }

    @Override
    @Transactional
    public void setMemberCap(UUID organizationId, UUID userId, Integer monthlyCap) {
        MemberCreditCap existing = memberCaps.findByOrganizationIdAndUserId(organizationId, userId).orElse(null);
        if (monthlyCap == null || monthlyCap <= 0) {
            if (existing != null) {
                memberCaps.delete(existing); // clear the cap → unlimited
            }
            return;
        }
        if (existing == null) {
            memberCaps.save(new MemberCreditCap(organizationId, userId, monthlyCap));
        } else {
            existing.setMonthlyCap(monthlyCap);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public java.util.Map<UUID, Integer> memberCaps(UUID organizationId) {
        java.util.Map<UUID, Integer> caps = new java.util.HashMap<>();
        for (MemberCreditCap cap : memberCaps.findByOrganizationId(organizationId)) {
            caps.put(cap.getUserId(), cap.getMonthlyCap());
        }
        return caps;
    }

    @Override
    @Transactional(readOnly = true)
    public java.util.Map<UUID, Long> creditsUsedByActor(UUID organizationId) {
        return wallets.findByOrganizationId(organizationId)
                .map(wallet -> {
                    java.util.Map<UUID, Long> usage = new java.util.HashMap<>();
                    for (CreditLedgerRepository.ActorUsage row : ledger.usageByActor(wallet.getId())) {
                        usage.put(row.getActorId(), row.getUsed());
                    }
                    return usage;
                })
                .orElseGet(java.util.Map::of);
    }

    /**
     * Consume {@code amount} credits from the wallet's lots, soonest expiry first.
     * The caller MUST already hold the wallet lock so this is serialized. Throws
     * {@code INSUFFICIENT_CREDITS} if the spendable balance is too low.
     */
    private List<LotAllocation> allocateFifo(UUID walletId, int amount) {
        List<CreditLot> consumable = lots.findConsumable(walletId, Instant.now());
        int available = consumable.stream().mapToInt(CreditLot::getRemaining).sum();
        if (available < amount) {
            throw AppException.insufficientCredits(amount, available);
        }
        List<LotAllocation> allocations = new ArrayList<>();
        int outstanding = amount;
        for (CreditLot lot : consumable) {
            if (outstanding == 0) {
                break;
            }
            int take = Math.min(outstanding, lot.getRemaining());
            lot.consume(take);
            allocations.add(new LotAllocation(lot.getId(), take));
            outstanding -= take;
        }
        return allocations;
    }

    private CreditLedgerEntry requireHold(UUID holdId) {
        CreditLedgerEntry entry = ledger.findById(holdId)
                .orElseThrow(() -> AppException.notFound("Hold not found: " + holdId));
        if (entry.getType() != LedgerType.HOLD) {
            throw AppException.conflict("Ledger entry " + holdId + " is not a hold.");
        }
        return entry;
    }

    private CreditWallet lockOrCreateWallet(UUID organizationId) {
        Optional<CreditWallet> existing = wallets.lockByOrganizationId(organizationId);
        if (existing.isPresent()) {
            return existing.get();
        }
        wallets.saveAndFlush(new CreditWallet(organizationId));
        return wallets.lockByOrganizationId(organizationId)
                .orElseThrow(() -> new IllegalStateException(
                        "Wallet creation race for organization " + organizationId));
    }
}
