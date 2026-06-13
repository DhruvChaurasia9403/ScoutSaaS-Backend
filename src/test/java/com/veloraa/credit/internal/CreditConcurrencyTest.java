package com.veloraa.credit.internal;

import com.veloraa.credit.api.CreditSource;
import com.veloraa.shared.error.AppException;
import com.veloraa.shared.error.ErrorCode;
import com.veloraa.shared.id.UuidV7;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

class CreditConcurrencyTest extends AbstractCreditTest {

    /**
     * Fire many simultaneous 1-credit holds at a wallet that only has 5 credits.
     * Exactly 5 must succeed and the rest must fail with INSUFFICIENT_CREDITS -
     * proving the per-wallet pessimistic lock serializes spending and no two
     * threads can spend the same credit.
     */
    @Test
    void parallelHoldsCannotDoubleSpend() throws Exception {
        UUID org = seedOrganization();
        credit.grant(org, 5, CreditSource.PURCHASE, null, Instant.now().plus(365, ChronoUnit.DAYS), null);

        int threadCount = 20;
        ExecutorService pool = Executors.newFixedThreadPool(threadCount);
        CountDownLatch startGun = new CountDownLatch(1);
        AtomicInteger succeeded = new AtomicInteger();
        AtomicInteger insufficient = new AtomicInteger();
        List<Future<?>> futures = new ArrayList<>();

        for (int i = 0; i < threadCount; i++) {
            futures.add(pool.submit(() -> {
                startGun.await(); // all threads pile in at once
                try {
                    credit.hold(org, 1, "ANALYZE_LEAD", UuidV7.generate(), null);
                    succeeded.incrementAndGet();
                } catch (AppException e) {
                    if (e.code() == ErrorCode.INSUFFICIENT_CREDITS) {
                        insufficient.incrementAndGet();
                    } else {
                        throw e; // any other error fails the test
                    }
                }
                return null;
            }));
        }

        startGun.countDown();
        for (Future<?> future : futures) {
            future.get(30, TimeUnit.SECONDS);
        }
        pool.shutdown();

        assertThat(succeeded.get()).isEqualTo(5);
        assertThat(insufficient.get()).isEqualTo(threadCount - 5);
        assertThat(credit.balance(org)).isZero();

        UUID walletId = walletIdOf(org);
        assertThat(ledger.countByWalletIdAndType(walletId, LedgerType.HOLD)).isEqualTo(5);
        assertThat(lots.sumSpendable(walletId, Instant.now())).isZero();
    }
}
