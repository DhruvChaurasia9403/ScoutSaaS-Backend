package com.veloraa.org.api;

import java.time.Instant;
import java.util.UUID;

/** An organization as the platform admin sees it (owner + size + age). */
public record OrgAdminView(
        UUID id,
        String name,
        String slug,
        boolean personal,
        UUID ownerId,
        Instant createdAt,
        long memberCount) {
}
