package com.veloraa.billing.api;

/** A purchasable credit pack as shown in the store. {@code amountMinor} is in the smallest unit (paise for INR). */
public record CreditPackView(String code, String label, int credits, long amountMinor, String currency) {
}
