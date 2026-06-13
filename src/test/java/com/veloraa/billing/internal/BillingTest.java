package com.veloraa.billing.internal;

import com.veloraa.billing.api.BillingFacade;
import com.veloraa.billing.api.CreditPackView;
import com.veloraa.billing.api.OrderView;
import com.veloraa.billing.api.PaymentResultView;
import com.veloraa.credit.api.CreditFacade;
import com.veloraa.shared.error.AppException;
import com.veloraa.shared.error.ErrorCode;
import com.veloraa.shared.id.UuidV7;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

/**
 * Billing: pack catalogue, order creation, and the two idempotent fulfillment
 * paths (browser verify + webhook). Signatures are real HMACs over known test
 * secrets; only the Razorpay order-creation HTTP call is stubbed.
 */
@SpringBootTest
@ActiveProfiles("local")
@TestPropertySource(properties = {
        "veloraa.billing.razorpay.key-id=rzp_test_key",
        "veloraa.billing.razorpay.key-secret=test_secret",
        "veloraa.billing.razorpay.webhook-secret=whsec_test",
})
class BillingTest {

    private static final String ORDER_ID = "order_test_1";

    @Autowired
    private BillingFacade billing;
    @Autowired
    private CreditFacade credit;
    @Autowired
    private JdbcTemplate jdbc;

    @MockitoBean
    private RazorpayClient razorpay;

    @BeforeEach
    void reset() {
        jdbc.execute("TRUNCATE TABLE users CASCADE"); // cascades orgs -> payments + credit lots
        when(razorpay.createOrder(anyLong(), anyString(), anyString(), any()))
                .thenReturn(new RazorpayClient.RazorpayOrder(ORDER_ID, 99900L, "INR"));
    }

    @Test
    void listsTheSeededCatalogue() {
        java.util.List<CreditPackView> packs = billing.listPacks();
        assertThat(packs).hasSize(2);
        assertThat(packs).anySatisfy(p -> {
            assertThat(p.code()).isEqualTo("STARTER_200");
            assertThat(p.credits()).isEqualTo(200);
            assertThat(p.amountMinor()).isEqualTo(99900L);
            assertThat(p.currency()).isEqualTo("INR");
        });
    }

    @Test
    void createOrderRecordsAPendingPayment() {
        UUID orgId = seedOrg();

        OrderView order = billing.createOrder(orgId, UuidV7.generate(), "STARTER_200");

        assertThat(order.orderId()).isEqualTo(ORDER_ID);
        assertThat(order.credits()).isEqualTo(200);
        assertThat(order.amountMinor()).isEqualTo(99900L);
        assertThat(order.keyId()).isEqualTo("rzp_test_key");
        assertThat(paymentStatus(ORDER_ID)).isEqualTo("CREATED");
        assertThat(credit.balance(orgId)).isZero(); // nothing granted until paid
    }

    @Test
    void unknownPackIsRejected() {
        UUID orgId = seedOrg();
        assertThatThrownBy(() -> billing.createOrder(orgId, UuidV7.generate(), "NOPE"))
                .isInstanceOfSatisfying(AppException.class,
                        e -> assertThat(e.code()).isEqualTo(ErrorCode.VALIDATION_ERROR));
    }

    @Test
    void verifyWithValidSignatureGrantsCreditsExactlyOnce() {
        UUID orgId = seedOrg();
        UUID userId = UuidV7.generate();
        billing.createOrder(orgId, userId, "STARTER_200");
        String paymentId = "pay_test_1";
        String signature = RazorpaySignatures.hmacSha256Hex(ORDER_ID + "|" + paymentId, "test_secret");

        PaymentResultView result = billing.verifyPayment(orgId, userId, ORDER_ID, paymentId, signature);

        assertThat(result.status()).isEqualTo("PAID");
        assertThat(result.creditsGranted()).isEqualTo(200);
        assertThat(result.balance()).isEqualTo(200);
        assertThat(credit.balance(orgId)).isEqualTo(200);

        // Verifying again must not double-grant.
        PaymentResultView again = billing.verifyPayment(orgId, userId, ORDER_ID, paymentId, signature);
        assertThat(again.balance()).isEqualTo(200);
        assertThat(credit.balance(orgId)).isEqualTo(200);
    }

    @Test
    void verifyWithBadSignatureGrantsNothing() {
        UUID orgId = seedOrg();
        UUID userId = UuidV7.generate();
        billing.createOrder(orgId, userId, "STARTER_200");

        assertThatThrownBy(() -> billing.verifyPayment(orgId, userId, ORDER_ID, "pay_x", "deadbeef"))
                .isInstanceOfSatisfying(AppException.class,
                        e -> assertThat(e.code()).isEqualTo(ErrorCode.VALIDATION_ERROR));
        assertThat(credit.balance(orgId)).isZero();
        assertThat(paymentStatus(ORDER_ID)).isEqualTo("CREATED");
    }

    @Test
    void webhookGrantsCreditsAndIsIdempotentWithVerify() {
        UUID orgId = seedOrg();
        UUID userId = UuidV7.generate();
        billing.createOrder(orgId, userId, "STARTER_200");
        String payload = "{\"event\":\"payment.captured\",\"payload\":{\"payment\":{\"entity\":"
                + "{\"id\":\"pay_wh_1\",\"order_id\":\"" + ORDER_ID + "\"}}}}";
        String signature = RazorpaySignatures.hmacSha256Hex(payload, "whsec_test");

        billing.handleWebhook(payload, signature);
        assertThat(credit.balance(orgId)).isEqualTo(200);

        // Webhook retry — still once.
        billing.handleWebhook(payload, signature);
        assertThat(credit.balance(orgId)).isEqualTo(200);

        // And the browser verify arriving late doesn't grant a second time.
        String verifySig = RazorpaySignatures.hmacSha256Hex(ORDER_ID + "|pay_wh_1", "test_secret");
        billing.verifyPayment(orgId, userId, ORDER_ID, "pay_wh_1", verifySig);
        assertThat(credit.balance(orgId)).isEqualTo(200);
    }

    @Test
    void webhookWithBadSignatureGrantsNothing() {
        UUID orgId = seedOrg();
        billing.createOrder(orgId, UuidV7.generate(), "STARTER_200");
        String payload = "{\"event\":\"payment.captured\",\"payload\":{\"payment\":{\"entity\":"
                + "{\"id\":\"pay_wh_1\",\"order_id\":\"" + ORDER_ID + "\"}}}}";

        assertThatThrownBy(() -> billing.handleWebhook(payload, "wrong"))
                .isInstanceOfSatisfying(AppException.class,
                        e -> assertThat(e.code()).isEqualTo(ErrorCode.VALIDATION_ERROR));
        assertThat(credit.balance(orgId)).isZero();
    }

    private String paymentStatus(String orderId) {
        return jdbc.queryForObject(
                "SELECT status FROM payments WHERE provider_order_id = ?", String.class, orderId);
    }

    private UUID seedOrg() {
        UUID userId = UuidV7.generate();
        String suffix = UUID.randomUUID().toString().substring(0, 12);
        jdbc.update("INSERT INTO users (id, google_sub, email, name) VALUES (?, ?, ?, ?)",
                userId, "sub-" + suffix, suffix + "@test.dev", "Test User");
        UUID orgId = UuidV7.generate();
        jdbc.update("INSERT INTO organizations (id, name, slug, is_personal, owner_id) VALUES (?, ?, ?, ?, ?)",
                orgId, "Org " + suffix, "org-" + suffix, true, userId);
        return orgId;
    }
}
