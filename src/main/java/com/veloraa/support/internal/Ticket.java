package com.veloraa.support.internal;

import com.veloraa.shared.domain.BaseEntity;
import com.veloraa.support.api.TicketStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

import java.util.UUID;

@Entity
@Table(name = "support_tickets")
class Ticket extends BaseEntity {

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "user_email", nullable = false, updatable = false)
    private String userEmail;

    @Column(name = "organization_id", updatable = false)
    private UUID organizationId;

    @Column(name = "subject", nullable = false, updatable = false)
    private String subject;

    @Column(name = "description", nullable = false, updatable = false)
    private String description;

    @Column(name = "page_url", updatable = false)
    private String pageUrl;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private TicketStatus status = TicketStatus.OPEN;

    protected Ticket() {
    }

    Ticket(UUID userId, String userEmail, UUID organizationId, String subject, String description, String pageUrl) {
        this.userId = userId;
        this.userEmail = userEmail;
        this.organizationId = organizationId;
        this.subject = subject;
        this.description = description;
        this.pageUrl = pageUrl;
        this.status = TicketStatus.OPEN;
    }

    UUID getUserId() {
        return userId;
    }

    String getUserEmail() {
        return userEmail;
    }

    UUID getOrganizationId() {
        return organizationId;
    }

    String getSubject() {
        return subject;
    }

    String getDescription() {
        return description;
    }

    String getPageUrl() {
        return pageUrl;
    }

    TicketStatus getStatus() {
        return status;
    }

    void changeStatus(TicketStatus status) {
        this.status = status;
    }
}
