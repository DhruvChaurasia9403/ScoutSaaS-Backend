package com.veloraa.billing.api;

/** Outcome of confirming a payment: the order's status, credits granted, and the org's new balance. */
public record PaymentResultView(String status, int creditsGranted, int balance) {
}
