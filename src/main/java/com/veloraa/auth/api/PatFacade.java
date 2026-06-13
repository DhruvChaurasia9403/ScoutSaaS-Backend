package com.veloraa.auth.api;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Personal access tokens — credentials for the MCP server (and future API clients).
 * Each PAT is scoped to one organization and a permission level.
 */
public interface PatFacade {

    /**
     * Create a PAT for the user in the given org. {@code scopeLevel} is "read" or
     * "write" (write implies read). Returns the raw token, shown only this once.
     */
    CreatedPat create(UUID userId, UUID organizationId, String name, String scopeLevel);

    /** The user's active (non-revoked) tokens. */
    List<PatView> list(UUID userId);

    /** Revoke one of the user's tokens. No-op if it isn't theirs. */
    void revoke(UUID userId, UUID patId);

    /** Validate a raw token; updates last-used. Empty if unknown, revoked, or expired. */
    Optional<PatPrincipal> authenticate(String rawToken);
}
