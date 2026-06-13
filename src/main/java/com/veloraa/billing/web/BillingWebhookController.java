package com.veloraa.billing.web;

import com.veloraa.billing.api.BillingFacade;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Razorpay calls this server-to-server when a payment is captured. It's public
 * (no user) but the raw body is HMAC-verified against the webhook secret before
 * anything happens. Fulfillment is idempotent, so retries are safe.
 */
@RestController
@RequestMapping("/api/v1/billing")
class BillingWebhookController {

    private final BillingFacade billing;

    BillingWebhookController(BillingFacade billing) {
        this.billing = billing;
    }

    @PostMapping("/webhook")
    ResponseEntity<Void> webhook(@RequestBody String payload,
                                 @RequestHeader(name = "X-Razorpay-Signature", required = false) String signature) {
        billing.handleWebhook(payload, signature);
        return ResponseEntity.ok().build();
    }
}
