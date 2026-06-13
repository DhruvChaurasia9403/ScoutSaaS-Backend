package com.veloraa.billing.api;

/**
 * Everything the client needs to open Razorpay Checkout: the order id, the amount
 * to display, and the public key id. The key secret never leaves the server.
 */
public record OrderView(String orderId, String packCode, int credits,
                        long amountMinor, String currency, String keyId) {
}
