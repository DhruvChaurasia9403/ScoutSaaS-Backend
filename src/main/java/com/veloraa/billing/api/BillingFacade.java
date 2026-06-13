package com.veloraa.billing.api;

import java.util.List;
import java.util.UUID;

/**
 * Credit-pack purchases via Razorpay. Credits are granted exactly once per paid
 * order — whichever of the synchronous {@link #verifyPayment} or the asynchronous
 * {@link #handleWebhook} arrives first wins, the other is a no-op.
 */
public interface BillingFacade {

    /** Active packs for the store, in display order. */
    List<CreditPackView> listPacks();

    /** Create a Razorpay order for a pack and record it as pending. */
    OrderView createOrder(UUID organizationId, UUID userId, String packCode);

    /**
     * Confirm a payment from the browser checkout callback (signature-verified).
     * Idempotent: grants the pack's credits once, then reports the new balance.
     */
    PaymentResultView verifyPayment(UUID organizationId, UUID userId,
                                    String orderId, String paymentId, String signature);

    /** Handle a Razorpay webhook (raw body + signature header). Idempotent. */
    void handleWebhook(String payload, String signature);
}
