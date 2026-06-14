package com.veloraa.billing.internal;

import com.veloraa.shared.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/** A credit-pack purchase order and its lifecycle (CREATED -> PAID/FAILED). */
@Entity
@Table(name = "payments")
class Payment extends BaseEntity {

    @Column(name = "organization_id", nullable = false, updatable = false)
    private UUID organizationId;

    @Column(name = "user_id", updatable = false)
    private UUID userId;

    @Column(name = "pack_code", nullable = false, updatable = false)
    private String packCode;

    @Column(name = "credits", nullable = false, updatable = false)
    private int credits;

    @Column(name = "amount_minor", nullable = false, updatable = false)
    private long amountMinor;

    @Column(name = "currency", nullable = false, updatable = false)
    private String currency;

    @Column(name = "provider", nullable = false, updatable = false)
    private String provider = "RAZORPAY";

    @Column(name = "provider_order_id", nullable = false, updatable = false)
    private String providerOrderId;

    @Column(name = "provider_payment_id")
    private String providerPaymentId;

    @Column(name = "status", nullable = false)
    private String status = "CREATED";

    @Column(name = "credited_at")
    private Instant creditedAt;

    protected Payment() {
    }

    Payment(UUID organizationId, UUID userId, String packCode, int credits, long amountMinor,
            String currency, String providerOrderId) {
        this.organizationId = organizationId;
        this.userId = userId;
        this.packCode = packCode;
        this.credits = credits;
        this.amountMinor = amountMinor;
        this.currency = currency;
        this.providerOrderId = providerOrderId;
        this.status = "CREATED";
    }

    UUID getOrganizationId() {
        return organizationId;
    }

    UUID getUserId() {
        return userId;
    }

    String getPackCode() {
        return packCode;
    }

    int getCredits() {
        return credits;
    }

    long getAmountMinor() {
        return amountMinor;
    }

    String getCurrency() {
        return currency;
    }

    String getProviderPaymentId() {
        return providerPaymentId;
    }

    String getProviderOrderId() {
        return providerOrderId;
    }

    String getStatus() {
        return status;
    }

    boolean isCredited() {
        return creditedAt != null;
    }

    /** Mark the order paid and the credits granted. Idempotent at the service layer via {@link #isCredited()}. */
    void markPaid(String providerPaymentId, Instant creditedAt) {
        this.status = "PAID";
        this.providerPaymentId = providerPaymentId;
        this.creditedAt = creditedAt;
    }
}
