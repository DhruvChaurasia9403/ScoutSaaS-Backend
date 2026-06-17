package com.veloraa.subscription.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

/** Admin override of a plan's price + monthly credits (keyed by the Plan enum name). */
@Entity
@Table(name = "plan_config")
class PlanConfig {

    @Id
    @Column(name = "plan_code")
    private String planCode;

    @Column(name = "price_usd_cents", nullable = false)
    private int priceUsdCents;

    @Column(name = "monthly_credits", nullable = false)
    private int monthlyCredits;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected PlanConfig() {
    }

    PlanConfig(String planCode, int priceUsdCents, int monthlyCredits) {
        this.planCode = planCode;
        this.priceUsdCents = priceUsdCents;
        this.monthlyCredits = monthlyCredits;
        this.updatedAt = Instant.now();
    }

    String getPlanCode() {
        return planCode;
    }

    int getPriceUsdCents() {
        return priceUsdCents;
    }

    int getMonthlyCredits() {
        return monthlyCredits;
    }

    void update(int priceUsdCents, int monthlyCredits) {
        this.priceUsdCents = priceUsdCents;
        this.monthlyCredits = monthlyCredits;
        this.updatedAt = Instant.now();
    }
}
