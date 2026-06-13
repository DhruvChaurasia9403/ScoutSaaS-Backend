package com.veloraa.auth.api;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** A personal access token as listed to its owner (never includes the raw secret). */
public record PatView(
        UUID id,
        UUID organizationId,
        String name,
        List<String> scopes,
        Instant lastUsedAt,
        Instant expiresAt,
        Instant createdAt) {
}
