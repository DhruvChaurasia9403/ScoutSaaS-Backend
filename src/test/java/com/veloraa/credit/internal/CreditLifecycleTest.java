package com.veloraa.credit.internal;

import com.veloraa.credit.api.CreditSource;
import com.veloraa.shared.error.AppException;
import com.veloraa.shared.error.ErrorCode;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CreditLifecycleTest extends AbstractCreditTest {

    private static final Instant FAR = Instant.now().plus(365, ChronoUnit.DAYS);

    @Test
    void grantIncreasesBalance() {
        UUID org = seedOrganization();
        credit.grant(org, 10, CreditSource.PURCHASE, null, FAR, null);
        assertThat(credit.balance(org)).isEqualTo(10);
        assertThat(ledger.countByWalletIdAndType(walletIdOf(org), LedgerType.GRANT)).isEqualTo(1);
    }

    @Test
    void grantIsIdempotentByKey() {
        UUID org = seedOrganization();
        credit.grant(org, 10, CreditSource.PURCHASE, null, FAR, "pay-123");
        credit.grant(org, 10, CreditSource.PURCHASE, null, FAR, "pay-123");
        assertThat(credit.balance(org)).isEqualTo(10);
    }

    @Test
    void holdThenCaptureKeepsTheCharge() {
        UUID org = seedOrganization();
        credit.grant(org, 10, CreditSource.PURCHASE, null, FAR, null);
        UUID hold = credit.hold(org, 3, "ANALYZE_LEAD", UUID.randomUUID(), null);
        assertThat(credit.balance(org)).isEqualTo(7);
        credit.capture(hold);
        assertThat(credit.balance(org)).isEqualTo(7);
        assertThat(ledger.countByWalletIdAndType(walletIdOf(org), LedgerType.CAPTURE)).isEqualTo(1);
    }

    @Test
    void holdThenReleaseRefundsTheCharge() {
        UUID org = seedOrganization();
        credit.grant(org, 10, CreditSource.PURCHASE, null, FAR, null);
        UUID hold = credit.hold(org, 4, "ANALYZE_LEAD", UUID.randomUUID(), null);
        assertThat(credit.balance(org)).isEqualTo(6);
        credit.release(hold);
        assertThat(credit.balance(org)).isEqualTo(10);
    }

    @Test
    void releaseIsIdempotent() {
        UUID org = seedOrganization();
        credit.grant(org, 10, CreditSource.PURCHASE, null, FAR, null);
        UUID hold = credit.hold(org, 4, "ANALYZE_LEAD", UUID.randomUUID(), null);
        credit.release(hold);
        credit.release(hold); // second call is a no-op
        assertThat(credit.balance(org)).isEqualTo(10);
    }

    @Test
    void capturingAReleasedHoldIsRejected() {
        UUID org = seedOrganization();
        credit.grant(org, 10, CreditSource.PURCHASE, null, FAR, null);
        UUID hold = credit.hold(org, 4, "ANALYZE_LEAD", UUID.randomUUID(), null);
        credit.release(hold);
        assertThatThrownBy(() -> credit.capture(hold))
                .isInstanceOfSatisfying(AppException.class,
                        e -> assertThat(e.code()).isEqualTo(ErrorCode.CONFLICT));
    }

    @Test
    void insufficientCreditsThrowsAndDoesNotCharge() {
        UUID org = seedOrganization();
        credit.grant(org, 2, CreditSource.PURCHASE, null, FAR, null);
        assertThatThrownBy(() -> credit.hold(org, 5, "ANALYZE_LEAD", UUID.randomUUID(), null))
                .isInstanceOfSatisfying(AppException.class, e -> {
                    assertThat(e.code()).isEqualTo(ErrorCode.INSUFFICIENT_CREDITS);
                    assertThat(e.properties()).containsEntry("required", 5).containsEntry("balance", 2);
                });
        assertThat(credit.balance(org)).isEqualTo(2);
    }

    @Test
    void holdIsIdempotentByKey() {
        UUID org = seedOrganization();
        credit.grant(org, 10, CreditSource.PURCHASE, null, FAR, null);
        UUID first = credit.hold(org, 3, "ANALYZE_LEAD", UUID.randomUUID(), "op-1");
        UUID second = credit.hold(org, 3, "ANALYZE_LEAD", UUID.randomUUID(), "op-1");
        assertThat(second).isEqualTo(first);
        assertThat(credit.balance(org)).isEqualTo(7); // charged only once
    }

    @Test
    void consumesLotsFifoBySoonestExpiry() {
        UUID org = seedOrganization();
        Instant soon = Instant.now().plus(2, ChronoUnit.DAYS);
        credit.grant(org, 3, CreditSource.SIGNUP_BONUS, null, soon, null);
        credit.grant(org, 5, CreditSource.PURCHASE, null, FAR, null);
        credit.hold(org, 4, "ANALYZE_LEAD", UUID.randomUUID(), null); // 3 from the soon lot + 1 from the far lot
        assertThat(credit.balance(org)).isEqualTo(4);
    }

    @Test
    void expiredLotsAreNotSpendableAndGetSwept() {
        UUID org = seedOrganization();
        Instant past = Instant.now().minus(1, ChronoUnit.DAYS);
        credit.grant(org, 5, CreditSource.SIGNUP_BONUS, null, past, null);
        assertThat(credit.balance(org)).isZero(); // expired lots are never spendable

        int swept = maintenance.expireLots();
        assertThat(swept).isEqualTo(1);
        assertThat(ledger.countByWalletIdAndType(walletIdOf(org), LedgerType.EXPIRE)).isEqualTo(1);
    }

    @Test
    void staleOpenHoldsAreReaped() {
        UUID org = seedOrganization();
        credit.grant(org, 10, CreditSource.PURCHASE, null, FAR, null);
        credit.hold(org, 3, "ANALYZE_LEAD", UUID.randomUUID(), null);
        assertThat(credit.balance(org)).isEqualTo(7);

        int reaped = maintenance.releaseHoldsOpenedBefore(Instant.now().plusSeconds(60));
        assertThat(reaped).isEqualTo(1);
        assertThat(credit.balance(org)).isEqualTo(10);
    }

    @Test
    void adminAdjustAddsAndDeducts() {
        UUID org = seedOrganization();
        credit.adminAdjust(org, 8, "goodwill top-up", UUID.randomUUID());
        assertThat(credit.balance(org)).isEqualTo(8);
        credit.adminAdjust(org, -3, "correction", UUID.randomUUID());
        assertThat(credit.balance(org)).isEqualTo(5);
    }

    @Test
    void reconcileCorrectsCachedBalanceDrift() {
        UUID org = seedOrganization();
        credit.grant(org, 10, CreditSource.PURCHASE, null, FAR, null);
        UUID walletId = walletIdOf(org);
        jdbc.update("UPDATE credit_wallets SET cached_balance = 999 WHERE id = ?", walletId);

        int truth = maintenance.reconcile(walletId);

        assertThat(truth).isEqualTo(10);
        Integer cached = jdbc.queryForObject(
                "SELECT cached_balance FROM credit_wallets WHERE id = ?", Integer.class, walletId);
        assertThat(cached).isEqualTo(10);
    }
}
