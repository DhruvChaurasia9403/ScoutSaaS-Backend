package com.veloraa.aicost.internal;

import com.veloraa.shared.domain.AbstractCreatedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.util.UUID;

/** One billable AI operation (for daily caps + cost visibility). */
@Entity
@Table(name = "ai_usage")
public class AiUsage extends AbstractCreatedEntity {

    @Column(name = "organization_id", nullable = false, updatable = false)
    private UUID organizationId;

    @Column(name = "operation", nullable = false, updatable = false)
    private String operation;

    @Column(name = "model")
    private String model;

    protected AiUsage() {
    }

    AiUsage(UUID organizationId, String operation, String model) {
        this.organizationId = organizationId;
        this.operation = operation;
        this.model = model;
    }
}
