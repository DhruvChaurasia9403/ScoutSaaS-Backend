package com.veloraa.admin.api;

import java.time.Instant;
import java.util.UUID;

/** One row in the admin org list. */
public record AdminOrgRow(
        UUID id,
        String name,
        boolean personal,
        String ownerEmail,
        long memberCount,
        Instant createdAt,
        int creditBalance,
        String planCode) {
}
