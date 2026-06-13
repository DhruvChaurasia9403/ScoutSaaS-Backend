package com.veloraa.billing.internal;

import com.veloraa.shared.error.AppException;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/**
 * Razorpay HMAC-SHA256 signature checks (no network). Used to confirm both the
 * browser checkout callback and the server-to-server webhook are genuinely from
 * Razorpay before any credits are granted.
 *
 * @see <a href="https://razorpay.com/docs/payments/payment-gateway/web-integration/standard/build-integration/#13-verify-payment-signature">Razorpay signature verification</a>
 */
final class RazorpaySignatures {

    private RazorpaySignatures() {
    }

    /** Checkout callback: HMAC(orderId|paymentId, keySecret) must equal the returned signature. */
    static boolean verifyPayment(String orderId, String paymentId, String signature, String keySecret) {
        return matches(hmacSha256Hex(orderId + "|" + paymentId, keySecret), signature);
    }

    /** Webhook: HMAC(rawBody, webhookSecret) must equal the X-Razorpay-Signature header. */
    static boolean verifyWebhook(String payload, String signature, String webhookSecret) {
        return matches(hmacSha256Hex(payload, webhookSecret), signature);
    }

    static String hmacSha256Hex(String data, String secret) {
        if (secret == null || secret.isBlank()) {
            throw AppException.upstream("Razorpay is not configured (missing secret).");
        }
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] digest = mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                hex.append(Character.forDigit((b >> 4) & 0xF, 16));
                hex.append(Character.forDigit(b & 0xF, 16));
            }
            return hex.toString();
        } catch (Exception e) {
            throw AppException.upstream("Could not compute Razorpay signature.");
        }
    }

    private static boolean matches(String expected, String actual) {
        return actual != null && MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8), actual.getBytes(StandardCharsets.UTF_8));
    }
}
