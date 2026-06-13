package com.veloraa.followup.internal;

import com.veloraa.followup.api.FollowupStatus;
import com.veloraa.shared.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

import java.util.UUID;

@Entity
@Table(name = "followup_sequences")
public class FollowupSequence extends BaseEntity {

    @Column(name = "organization_id", nullable = false, updatable = false)
    private UUID organizationId;

    @Column(name = "org_lead_id", nullable = false, updatable = false)
    private UUID orgLeadId;

    @Column(name = "actor_user_id")
    private UUID actorUserId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private FollowupStatus status = FollowupStatus.ACTIVE;

    protected FollowupSequence() {
    }

    FollowupSequence(UUID organizationId, UUID orgLeadId, UUID actorUserId) {
        this.organizationId = organizationId;
        this.orgLeadId = orgLeadId;
        this.actorUserId = actorUserId;
        this.status = FollowupStatus.ACTIVE;
    }

    public UUID getOrganizationId() {
        return organizationId;
    }

    public UUID getOrgLeadId() {
        return orgLeadId;
    }

    public UUID getActorUserId() {
        return actorUserId;
    }

    public FollowupStatus getStatus() {
        return status;
    }

    void cancel() {
        this.status = FollowupStatus.CANCELLED;
    }

    void markDone() {
        this.status = FollowupStatus.DONE;
    }
}
