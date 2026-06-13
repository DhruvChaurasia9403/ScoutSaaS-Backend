package com.veloraa.proposal.internal;

import com.veloraa.proposal.api.ProposalStatus;
import com.veloraa.shared.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/** A generated, editable, shareable project proposal. Body sections live as JSON in {@code content}. */
@Entity
@Table(name = "proposals")
public class Proposal extends BaseEntity {

    @Column(name = "organization_id", nullable = false, updatable = false)
    private UUID organizationId;

    @Column(name = "org_lead_id", nullable = false, updatable = false)
    private UUID orgLeadId;

    @Column(name = "lead_id", nullable = false, updatable = false)
    private UUID leadId;

    @Column(name = "title", nullable = false)
    private String title;

    @Column(name = "content", nullable = false)
    private String content;

    @Column(name = "price_minor", nullable = false)
    private long priceMinor;

    @Column(name = "currency", nullable = false)
    private String currency = "INR";

    @Column(name = "model")
    private String model;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private ProposalStatus status = ProposalStatus.DRAFT;

    @Column(name = "share_token")
    private String shareToken;

    @Column(name = "sent_at")
    private Instant sentAt;

    protected Proposal() {
    }

    Proposal(UUID organizationId, UUID orgLeadId, UUID leadId, String title, String content,
             String currency, String model) {
        this.organizationId = organizationId;
        this.orgLeadId = orgLeadId;
        this.leadId = leadId;
        this.title = title;
        this.content = content;
        this.currency = currency;
        this.model = model;
        this.status = ProposalStatus.DRAFT;
    }

    UUID getOrganizationId() {
        return organizationId;
    }

    UUID getOrgLeadId() {
        return orgLeadId;
    }

    String getTitle() {
        return title;
    }

    String getContent() {
        return content;
    }

    long getPriceMinor() {
        return priceMinor;
    }

    String getCurrency() {
        return currency;
    }

    String getModel() {
        return model;
    }

    ProposalStatus getStatus() {
        return status;
    }

    String getShareToken() {
        return shareToken;
    }

    Instant getSentAt() {
        return sentAt;
    }

    void edit(String title, String content, long priceMinor, String currency) {
        this.title = title;
        this.content = content;
        this.priceMinor = priceMinor;
        this.currency = currency;
    }

    /** Attach a share token (once) and mark SENT. */
    void share(String token) {
        if (this.shareToken == null) {
            this.shareToken = token;
        }
        this.status = ProposalStatus.SENT;
        this.sentAt = Instant.now();
    }

    void setStatus(ProposalStatus status) {
        this.status = status;
    }
}
