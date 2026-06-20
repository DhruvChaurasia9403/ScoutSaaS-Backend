package com.veloraa.credit.internal;

import com.veloraa.credit.api.CreditSource;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

interface CreditLotRepository extends JpaRepository<CreditLot, UUID> {

    /** Open, non-expired lots for a wallet, ordered for FIFO-by-soonest-expiry consumption. */
    @Query("""
            select l from CreditLot l
            where l.walletId = :walletId and l.remaining > 0 and l.expiresAt > :now
            order by l.expiresAt asc, l.createdAt asc
            """)
    List<CreditLot> findConsumable(@Param("walletId") UUID walletId, @Param("now") Instant now);

    /** Spendable balance: remaining across non-expired lots. */
    @Query("""
            select coalesce(sum(l.remaining), 0) from CreditLot l
            where l.walletId = :walletId and l.expiresAt > :now
            """)
    int sumSpendable(@Param("walletId") UUID walletId, @Param("now") Instant now);

    /** Remaining across ALL lots (the invariant the cached balance should equal). */
    @Query("select coalesce(sum(l.remaining), 0) from CreditLot l where l.walletId = :walletId")
    int sumAllRemaining(@Param("walletId") UUID walletId);

    /** Lots past expiry that still hold credits, for the expiry sweep. */
    @Query("select l from CreditLot l where l.expiresAt <= :now and l.remaining > 0")
    List<CreditLot> findExpired(@Param("now") Instant now);

    /** Platform-wide: total credits ever issued from a given source (e.g. PURCHASE = bought). */
    @Query("select coalesce(sum(l.amount), 0) from CreditLot l where l.source = :source")
    long sumAmountBySource(@Param("source") CreditSource source);

    /** Platform-wide: credits still live (sum of remaining across every lot). */
    @Query("select coalesce(sum(l.remaining), 0) from CreditLot l")
    long sumRemainingPlatform();
}
