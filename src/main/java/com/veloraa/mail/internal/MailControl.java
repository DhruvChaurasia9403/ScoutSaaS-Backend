package com.veloraa.mail.internal;

import com.veloraa.shared.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/** Single-row switch state for outbound platform email. */
@Entity
@Table(name = "mail_control")
class MailControl extends BaseEntity {

    @Column(name = "paused", nullable = false)
    private boolean paused = false;

    protected MailControl() {
    }

    boolean isPaused() {
        return paused;
    }

    void setPaused(boolean paused) {
        this.paused = paused;
    }
}
