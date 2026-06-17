package com.veloraa.subscription.internal;

import com.veloraa.shared.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.time.Instant;

/** A scheduled percentage discount, announced to all users when it starts. */
@Entity
@Table(name = "offers")
class Offer extends BaseEntity {

    @Column(name = "percent_off", nullable = false)
    private int percentOff;

    @Column(name = "label")
    private String label;

    @Column(name = "starts_at", nullable = false)
    private Instant startsAt;

    @Column(name = "ends_at", nullable = false)
    private Instant endsAt;

    @Column(name = "notified", nullable = false)
    private boolean notified;

    protected Offer() {
    }

    Offer(int percentOff, String label, Instant startsAt, Instant endsAt) {
        this.percentOff = percentOff;
        this.label = label;
        this.startsAt = startsAt;
        this.endsAt = endsAt;
    }

    int getPercentOff() {
        return percentOff;
    }

    String getLabel() {
        return label;
    }

    Instant getStartsAt() {
        return startsAt;
    }

    Instant getEndsAt() {
        return endsAt;
    }

    boolean isNotified() {
        return notified;
    }

    void markNotified() {
        this.notified = true;
    }
}
