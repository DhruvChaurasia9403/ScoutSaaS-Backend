package com.veloraa.billing.internal;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.veloraa.billing.api.BillingFacade;
import com.veloraa.billing.api.CreditPackView;
import com.veloraa.billing.api.OrderView;
import com.veloraa.billing.api.PaymentResultView;
import com.veloraa.auth.api.UserDirectoryFacade;
import com.veloraa.credit.api.CreditFacade;
import com.veloraa.credit.api.CreditSource;
import com.veloraa.mail.api.NotificationFacade;
import com.veloraa.shared.error.AppException;
import com.veloraa.shared.tx.AfterCommit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Credit-pack purchases. {@link #createOrder} opens a Razorpay order and records it
 * pending; {@link #verifyPayment} (browser callback) and {@link #handleWebhook}
 * (server-to-server) both funnel into {@link #fulfill}, which grants the pack's
 * credits exactly once — guarded by a row lock plus {@code payments.credited_at},
 * and by the credit ledger's own idempotency key as a second line of defence.
 */
@Service
class BillingService implements BillingFacade {

    private static final Logger log = LoggerFactory.getLogger(BillingService.class);

    private final CreditPackRepository packs;
    private final PaymentRepository payments;
    private final RazorpayClient razorpay;
    private final CreditFacade credit;
    private final BillingProperties properties;
    private final ObjectMapper objectMapper;
    private final UserDirectoryFacade users;
    private final NotificationFacade notifications;
    private final com.veloraa.alerts.api.AlertFacade alerts;

    BillingService(CreditPackRepository packs, PaymentRepository payments, RazorpayClient razorpay,
                   CreditFacade credit, BillingProperties properties, ObjectMapper objectMapper,
                   UserDirectoryFacade users, NotificationFacade notifications,
                   com.veloraa.alerts.api.AlertFacade alerts) {
        this.packs = packs;
        this.payments = payments;
        this.razorpay = razorpay;
        this.credit = credit;
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.users = users;
        this.notifications = notifications;
        this.alerts = alerts;
    }

    @Override
    @Transactional(readOnly = true)
    public List<CreditPackView> listPacks() {
        return packs.findByActiveTrueOrderBySortOrderAsc().stream()
                .map(p -> new CreditPackView(p.getCode(), p.getLabel(), p.getCredits(),
                        p.getAmountMinor(), p.getCurrency()))
                .toList();
    }

    @Override
    @Transactional
    public OrderView createOrder(UUID organizationId, UUID userId, String packCode) {
        CreditPack pack = packs.findByCodeAndActiveTrue(packCode)
                .orElseThrow(() -> AppException.validation("Unknown credit pack: " + packCode));

        String receipt = "rcpt_" + UUID.randomUUID().toString().replace("-", "").substring(0, 20);
        Map<String, String> notes = Map.of(
                "organizationId", organizationId.toString(),
                "userId", String.valueOf(userId),
                "packCode", pack.getCode());
        RazorpayClient.RazorpayOrder order = razorpay.createOrder(
                pack.getAmountMinor(), pack.getCurrency(), receipt, notes);

        payments.save(new Payment(organizationId, userId, pack.getCode(), pack.getCredits(),
                pack.getAmountMinor(), pack.getCurrency(), order.id()));

        return new OrderView(order.id(), pack.getCode(), pack.getCredits(),
                pack.getAmountMinor(), pack.getCurrency(), properties.getRazorpay().getKeyId());
    }

    @Override
    @Transactional
    public PaymentResultView verifyPayment(UUID organizationId, UUID userId,
                                           String orderId, String paymentId, String signature) {
        if (!RazorpaySignatures.verifyPayment(orderId, paymentId, signature,
                properties.getRazorpay().getKeySecret())) {
            throw AppException.validation("Payment signature verification failed.");
        }
        Payment payment = fulfill(orderId, paymentId, organizationId);
        return new PaymentResultView(payment.getStatus(), payment.getCredits(),
                credit.balance(payment.getOrganizationId()));
    }

    @Override
    @Transactional
    public void handleWebhook(String payload, String signature) {
        if (!RazorpaySignatures.verifyWebhook(payload, signature, properties.getRazorpay().getWebhookSecret())) {
            throw AppException.validation("Webhook signature verification failed.");
        }
        try {
            JsonNode root = objectMapper.readTree(payload);
            String event = root.path("event").asText("");
            if (!event.equals("payment.captured") && !event.equals("order.paid")) {
                return; // we only act on a confirmed payment
            }
            JsonNode entity = root.path("payload").path("payment").path("entity");
            String orderId = entity.path("order_id").asText(null);
            String paymentId = entity.path("id").asText(null);
            if (orderId == null) {
                log.warn("Razorpay webhook '{}' had no order_id; ignoring.", event);
                return;
            }
            fulfill(orderId, paymentId, null);
        } catch (AppException e) {
            throw e;
        } catch (Exception e) {
            throw AppException.upstream("Could not parse the Razorpay webhook payload.");
        }
    }

    /**
     * Grant a paid order's credits once. {@code expectedOrg}, when non-null (the
     * verify path), guards against confirming someone else's order.
     */
    private Payment fulfill(String orderId, String paymentId, UUID expectedOrg) {
        Payment payment = payments.findByProviderOrderIdForUpdate(orderId)
                .orElseThrow(() -> AppException.notFound("Unknown payment order: " + orderId));
        if (expectedOrg != null && !payment.getOrganizationId().equals(expectedOrg)) {
            throw AppException.notFound("Unknown payment order: " + orderId);
        }
        if (payment.isCredited()) {
            return payment; // already fulfilled by the other path — no-op
        }
        Instant expiresAt = Instant.now().plus(properties.getCreditExpiryDays(), ChronoUnit.DAYS);
        credit.grant(payment.getOrganizationId(), payment.getCredits(), CreditSource.PURCHASE,
                payment.getId(), expiresAt, "pay:" + orderId);
        payment.markPaid(paymentId, Instant.now());
        log.info("Granted {} credits to org {} for order {}.",
                payment.getCredits(), payment.getOrganizationId(), orderId);

        // Email the buyer a receipt + record in-app notifications after the grant commits (best-effort).
        UUID buyerId = payment.getUserId();
        UUID org = payment.getOrganizationId();
        int credits = payment.getCredits();
        String packCode = payment.getPackCode();
        NotificationFacade.Receipt receipt = new NotificationFacade.Receipt(
                packCode, credits, payment.getAmountMinor(),
                payment.getCurrency(), payment.getProviderPaymentId());
        java.util.List<UUID> adminIds = users.adminUserIds();
        AfterCommit.run(() -> {
            users.findContact(buyerId).ifPresent(buyer ->
                    notifications.sendPaymentReceipt(buyer.email(), buyer.name(), receipt));
            alerts.toOrgMembers(org, null, com.veloraa.alerts.api.AlertCategory.BILLING,
                    com.veloraa.alerts.api.AlertSeverity.SUCCESS, "CREDITS_PURCHASED",
                    credits + " credits added", "Your " + packCode + " purchase is complete.", null);
            alerts.toUsers(adminIds, null, com.veloraa.alerts.api.AlertCategory.PLATFORM,
                    com.veloraa.alerts.api.AlertSeverity.SUCCESS, "PURCHASE",
                    "New purchase", credits + " credits (" + packCode + ") were bought.", "/admin");
        });
        return payment;
    }
}
