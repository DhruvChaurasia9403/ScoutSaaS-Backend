package com.veloraa.billing.internal;

import java.util.Map;

/** The Razorpay Orders API. Behind an interface so order creation is testable without a network call. */
interface RazorpayClient {

    /** Create an order; returns the Razorpay order id (and echoes amount/currency). */
    RazorpayOrder createOrder(long amountMinor, String currency, String receipt, Map<String, String> notes);

    record RazorpayOrder(String id, long amount, String currency) {
    }
}
