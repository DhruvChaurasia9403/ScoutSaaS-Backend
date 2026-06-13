package com.veloraa.billing.internal;

import com.veloraa.shared.domain.AbstractCreatedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/** A purchasable credit pack (seeded in V13; editable via the table). Read-only at runtime. */
@Entity
@Table(name = "credit_packs")
class CreditPack extends AbstractCreatedEntity {

    @Column(name = "code", nullable = false, updatable = false)
    private String code;

    @Column(name = "label", nullable = false)
    private String label;

    @Column(name = "credits", nullable = false)
    private int credits;

    @Column(name = "amount_minor", nullable = false)
    private long amountMinor;

    @Column(name = "currency", nullable = false)
    private String currency;

    @Column(name = "active", nullable = false)
    private boolean active = true;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    protected CreditPack() {
    }

    String getCode() {
        return code;
    }

    String getLabel() {
        return label;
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
}
