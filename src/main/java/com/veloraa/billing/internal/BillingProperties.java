package com.veloraa.billing.internal;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Binds {@code veloraa.billing.*}: Razorpay keys, the default currency, and purchased-credit expiry. */
@ConfigurationProperties(prefix = "veloraa.billing")
public class BillingProperties {

    private final Razorpay razorpay = new Razorpay();
    private String currency = "INR";
    private int creditExpiryDays = 365;

    public Razorpay getRazorpay() {
        return razorpay;
    }

    public String getCurrency() {
        return currency;
    }

    public void setCurrency(String currency) {
        this.currency = currency;
    }

    public int getCreditExpiryDays() {
        return creditExpiryDays;
    }

    public void setCreditExpiryDays(int creditExpiryDays) {
        this.creditExpiryDays = creditExpiryDays;
    }

    /** Razorpay API credentials. The webhook secret is set in the Razorpay dashboard. */
    public static class Razorpay {
        private String keyId;
        private String keySecret;
        private String webhookSecret;

        public String getKeyId() {
            return keyId;
        }

        public void setKeyId(String keyId) {
            this.keyId = keyId;
        }

        public String getKeySecret() {
            return keySecret;
        }

        public void setKeySecret(String keySecret) {
            this.keySecret = keySecret;
        }

        public String getWebhookSecret() {
            return webhookSecret;
        }

        public void setWebhookSecret(String webhookSecret) {
            this.webhookSecret = webhookSecret;
        }
    }
}
