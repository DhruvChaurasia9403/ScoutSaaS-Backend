package com.veloraa.inbox.internal;

import com.veloraa.shared.domain.AbstractCreatedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/** One org's running contact history with a shared (global) lead. {@code createdAt} = first contact. */
@Entity
@Table(name = "lead_contacts")
class LeadContact extends AbstractCreatedEntity {

    @Column(name = "lead_id", nullable = false, updatable = false)
    private UUID leadId;

    @Column(name = "organization_id", nullable = false, updatable = false)
    private UUID organizationId;

    @Column(name = "last_contacted_at", nullable = false)
    private Instant lastContactedAt;

    @Column(name = "send_count", nullable = false)
    private int sendCount;

    protected LeadContact() {
    }

    LeadContact(UUID leadId, UUID organizationId) {
        this.leadId = leadId;
        this.organizationId = organizationId;
        this.lastContactedAt = Instant.now();
        this.sendCount = 0;
    }

    UUID getOrganizationId() {
        return organizationId;
    }

    Instant getLastContactedAt() {
        return lastContactedAt;
    }

    void recordSend() {
        this.lastContactedAt = Instant.now();
        this.sendCount++;
    }
}
