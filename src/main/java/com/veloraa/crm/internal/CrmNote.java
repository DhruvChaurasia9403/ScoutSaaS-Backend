package com.veloraa.crm.internal;

import com.veloraa.shared.domain.AbstractCreatedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.util.UUID;

@Entity
@Table(name = "crm_notes")
public class CrmNote extends AbstractCreatedEntity {

    @Column(name = "organization_id", nullable = false, updatable = false)
    private UUID organizationId;

    @Column(name = "org_lead_id", nullable = false, updatable = false)
    private UUID orgLeadId;

    @Column(name = "author_user_id")
    private UUID authorUserId;

    @Column(name = "body", nullable = false)
    private String body;

    protected CrmNote() {
    }

    CrmNote(UUID organizationId, UUID orgLeadId, UUID authorUserId, String body) {
        this.organizationId = organizationId;
        this.orgLeadId = orgLeadId;
        this.authorUserId = authorUserId;
        this.body = body;
    }

    public String getBody() {
        return body;
    }

    public UUID getAuthorUserId() {
        return authorUserId;
    }
}
