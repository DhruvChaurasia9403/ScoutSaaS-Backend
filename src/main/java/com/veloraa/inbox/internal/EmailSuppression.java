package com.veloraa.inbox.internal;

import com.veloraa.shared.domain.AbstractCreatedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.util.UUID;

/** A do-not-email entry (unsubscribe / bounce / manual). Email is stored normalized (lowercase). */
@Entity
@Table(name = "email_suppressions")
public class EmailSuppression extends AbstractCreatedEntity {

    @Column(name = "organization_id", nullable = false, updatable = false)
    private UUID organizationId;

    @Column(name = "email", nullable = false, updatable = false)
    private String email;

    @Column(name = "reason")
    private String reason;

    protected EmailSuppression() {
    }

    EmailSuppression(UUID organizationId, String email, String reason) {
        this.organizationId = organizationId;
        this.email = email;
        this.reason = reason;
    }

    public String getEmail() {
        return email;
    }

    public String getReason() {
        return reason;
    }
}
