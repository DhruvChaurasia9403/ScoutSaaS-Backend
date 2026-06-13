package com.veloraa.crm.internal;

import com.veloraa.crm.api.CrmActivityType;
import com.veloraa.shared.domain.AbstractCreatedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

import java.util.UUID;

@Entity
@Table(name = "crm_activities")
public class CrmActivity extends AbstractCreatedEntity {

    @Column(name = "organization_id", nullable = false, updatable = false)
    private UUID organizationId;

    @Column(name = "org_lead_id", nullable = false, updatable = false)
    private UUID orgLeadId;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, updatable = false)
    private CrmActivityType type;

    @Column(name = "actor_user_id")
    private UUID actorUserId;

    @Column(name = "summary")
    private String summary;

    protected CrmActivity() {
    }

    CrmActivity(UUID organizationId, UUID orgLeadId, CrmActivityType type, UUID actorUserId, String summary) {
        this.organizationId = organizationId;
        this.orgLeadId = orgLeadId;
        this.type = type;
        this.actorUserId = actorUserId;
        this.summary = summary;
    }

    public CrmActivityType getType() {
        return type;
    }

    public UUID getActorUserId() {
        return actorUserId;
    }

    public String getSummary() {
        return summary;
    }
}
