package com.veloraa.credit.internal;

import com.veloraa.shared.error.AppException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Background maintenance for the credit system: expiry sweep, stale-hold reaper,
 * and nightly balance reconciliation.
 *
 * <p>These are plain callable methods for now. They'll be attached to a scheduler
 * (with ShedLock so only one instance runs each job) in the scheduling-infra step;
 * keeping them un-scheduled here also keeps the test suite deterministic.
 */
@Service
class CreditMaintenanceService {

    private static final Logger log = LoggerFactory.getLogger(CreditMaintenanceService.class);

    private final CreditWalletRepository wallets;
    private final CreditLotRepository lots;
    private final CreditLedgerRepository ledger;
    private final CreditService creditService;

    CreditMaintenanceService(CreditWalletRepository wallets, CreditLotRepository lots,
                             CreditLedgerRepository ledger, CreditService creditService) {
        this.wallets = wallets;
        this.lots = lots;
        this.ledger = ledger;
        this.creditService = creditService;
    }

    /** Zero every lot past its expiry, writing an EXPIRE ledger row for each. Runs daily. */
    @Scheduled(cron = "${veloraa.credit.expiry-cron:0 30 0 * * *}")
    @Transactional
    public int expireLots() {
        List<CreditLot> expired = lots.findExpired(Instant.now());
        for (CreditLot lot : expired) {
            int remaining = lot.getRemaining();
            lot.expireNow();
            ledger.save(CreditLedgerEntry.expire(lot.getWalletId(), remaining, lot.getId()));
            wallets.lockById(lot.getWalletId()).ifPresent(w -> w.addToCachedBalance(-remaining));
        }
        if (!expired.isEmpty()) {
            log.info("Expired {} credit lot(s)", expired.size());
        }
        return expired.size();
    }

    /** Release holds left OPEN longer than {@code maxAge} (their job likely died). Runs frequently. */
    public int releaseStaleHolds(Duration maxAge) {
        return releaseHoldsOpenedBefore(Instant.now().minus(maxAge));
    }

    /** Scheduled reaper: release holds left OPEN for more than an hour. Every ~15 min. */
    @Scheduled(cron = "${veloraa.credit.reaper-cron:0 */15 * * * *}")
    public void reapStaleHolds() {
        releaseStaleHolds(Duration.ofHours(1));
    }

    /** Visible for testing: release every OPEN hold created before {@code cutoff}. */
    int releaseHoldsOpenedBefore(Instant cutoff) {
        List<CreditLedgerEntry> stale =
                ledger.findByTypeAndHoldStatusAndCreatedAtBefore(LedgerType.HOLD, HoldStatus.OPEN, cutoff);
        int released = 0;
        for (CreditLedgerEntry hold : stale) {
            try {
                creditService.release(hold.getId()); // each release is its own transaction
                released++;
            } catch (AppException e) {
                log.warn("Could not release stale hold {}: {}", hold.getId(), e.getMessage());
            }
        }
        if (released > 0) {
            log.info("Released {} stale hold(s)", released);
        }
        return released;
    }

    /** Recompute every wallet's cached balance from its lots; logs and corrects drift. Runs nightly. */
    @Scheduled(cron = "${veloraa.credit.reconcile-cron:0 0 1 * * *}")
    public void reconcileAll() {
        wallets.findAll().forEach(w -> reconcile(w.getId()));
    }

    @Transactional
    public int reconcile(UUID walletId) {
        CreditWallet wallet = wallets.lockById(walletId)
                .orElseThrow(() -> AppException.notFound("Wallet not found: " + walletId));
        int truth = lots.sumAllRemaining(walletId);
        if (wallet.getCachedBalance() != truth) {
            log.warn("Credit drift on wallet {}: cached={} actual={} - correcting",
                    walletId, wallet.getCachedBalance(), truth);
            wallet.setCachedBalance(truth);
        }
        return truth;
    }
}
