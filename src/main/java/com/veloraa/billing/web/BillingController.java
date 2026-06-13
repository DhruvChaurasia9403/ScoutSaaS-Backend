package com.veloraa.billing.web;

import com.veloraa.auth.api.AuthPrincipal;
import com.veloraa.billing.api.BillingFacade;
import com.veloraa.billing.api.CreditPackView;
import com.veloraa.billing.api.OrderView;
import com.veloraa.billing.api.PaymentResultView;
import com.veloraa.org.api.OrgAccessFacade;
import com.veloraa.org.api.OrgRole;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** The credit store: list packs, open a Razorpay order, and confirm payment. */
@RestController
@RequestMapping("/api/v1")
class BillingController {

    private final BillingFacade billing;
    private final OrgAccessFacade orgAccess;

    BillingController(BillingFacade billing, OrgAccessFacade orgAccess) {
        this.billing = billing;
        this.orgAccess = orgAccess;
    }

    @GetMapping("/billing/packs")
    List<CreditPackView> packs() {
        return billing.listPacks();
    }

    @PostMapping("/orgs/{orgId}/billing/orders")
    OrderView createOrder(@PathVariable UUID orgId,
                          @RequestBody CreateOrderRequest request,
                          @AuthenticationPrincipal AuthPrincipal principal) {
        orgAccess.require(orgId, principal.userId(), OrgRole.ADMIN); // spending money: admin+
        return billing.createOrder(orgId, principal.userId(), request.packCode());
    }

    @PostMapping("/orgs/{orgId}/billing/verify")
    PaymentResultView verify(@PathVariable UUID orgId,
                             @RequestBody VerifyRequest request,
                             @AuthenticationPrincipal AuthPrincipal principal) {
        orgAccess.require(orgId, principal.userId(), OrgRole.MEMBER);
        return billing.verifyPayment(orgId, principal.userId(),
                request.orderId(), request.paymentId(), request.signature());
    }

    record CreateOrderRequest(String packCode) {
    }

    record VerifyRequest(String orderId, String paymentId, String signature) {
    }
}
