package com.veloraa.inbox.internal;

import com.veloraa.shared.domain.AbstractCreatedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/** A platform-wide do-not-contact entry. The email is stored salted-hashed, not in plaintext. */
@Entity
@Table(name = "global_suppressions")
class GlobalSuppression extends AbstractCreatedEntity {

    @Column(name = "email_hash", nullable = false, updatable = false)
    private String emailHash;

    @Column(name = "reason", nullable = false)
    private String reason;

    protected GlobalSuppression() {
    }

    GlobalSuppression(String emailHash, String reason) {
        this.emailHash = emailHash;
        this.reason = reason;
    }
}
