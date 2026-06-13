package com.veloraa.discovery.internal;

import com.veloraa.discovery.api.LeadStage;
import com.veloraa.shared.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

import java.util.UUID;

/** An organization's private working copy of a {@link Lead}: pipeline state and ownership. */
@Entity
@Table(name = "org_leads")
public class OrgLead extends BaseEntity {

    @Column(name = "organization_id", nullable = false, updatable = false)
    private UUID organizationId;

    @Column(name = "lead_id", nullable = false, updatable = false)
    private UUID leadId;

    @Enumerated(EnumType.STRING)
    @Column(name = "stage", nullable = false)
    private LeadStage stage = LeadStage.NEW;

    protected OrgLead() {
    }

    OrgLead(UUID organizationId, UUID leadId) {
        this.organizationId = organizationId;
        this.leadId = leadId;
        this.stage = LeadStage.NEW;
    }

    public UUID getOrganizationId() {
        return organizationId;
    }

    public UUID getLeadId() {
        return leadId;
    }

    public LeadStage getStage() {
        return stage;
    }

    public void changeStage(LeadStage stage) {
        this.stage = stage;
    }
}
