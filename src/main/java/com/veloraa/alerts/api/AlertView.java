package com.veloraa.alerts.api;

import java.time.Instant;
import java.util.UUID;

/**
 * One notification as the SPA sees it. {@code organizationId} is null for account-level items;
 * when present the panel shows a workspace chip (the SPA maps the id to a name it already holds).
 */
public record AlertView(
        UUID id,
        AlertCategory category,
        AlertSeverity severity,
        String type,
        String title,
        String body,
        String linkPath,
        UUID organizationId,
        boolean read,
        Instant createdAt) {
}
