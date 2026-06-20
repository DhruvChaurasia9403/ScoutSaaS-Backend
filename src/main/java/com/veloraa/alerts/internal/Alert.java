package com.veloraa.alerts.internal;

import com.veloraa.alerts.api.AlertCategory;
import com.veloraa.alerts.api.AlertSeverity;
import com.veloraa.shared.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/** One in-app notification for one recipient. */
@Entity
@Table(name = "alerts")
class Alert extends BaseEntity {

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "organization_id")
    private UUID organizationId;

    @Enumerated(EnumType.STRING)
    @Column(name = "category", nullable = false, updatable = false)
    private AlertCategory category;

    @Enumerated(EnumType.STRING)
    @Column(name = "severity", nullable = false, updatable = false)
    private AlertSeverity severity;

    @Column(name = "type", nullable = false, updatable = false)
    private String type;

    @Column(name = "title", nullable = false)
    private String title;

    @Column(name = "body")
    private String body;

    @Column(name = "link_path")
    private String linkPath;

    @Column(name = "read_at")
    private Instant readAt;

    protected Alert() {
    }

    Alert(UUID userId, UUID organizationId, AlertCategory category, AlertSeverity severity,
          String type, String title, String body, String linkPath) {
        this.userId = userId;
        this.organizationId = organizationId;
        this.category = category;
        this.severity = severity;
        this.type = type;
        this.title = title;
        this.body = body;
        this.linkPath = linkPath;
    }

    UUID getUserId() {
        return userId;
    }

    UUID getOrganizationId() {
        return organizationId;
    }

    AlertCategory getCategory() {
        return category;
    }

    AlertSeverity getSeverity() {
        return severity;
    }

    String getType() {
        return type;
    }

    String getTitle() {
        return title;
    }

    String getBody() {
        return body;
    }

    String getLinkPath() {
        return linkPath;
    }

    Instant getReadAt() {
        return readAt;
    }

    boolean isRead() {
        return readAt != null;
    }

    void markRead(Instant when) {
        if (this.readAt == null) {
            this.readAt = when;
        }
    }
}
