package com.veloraa.auth.api;

import java.util.List;
import java.util.UUID;

/** The identity behind a validated PAT: who, which org, and what they may do. */
public record PatPrincipal(UUID userId, UUID organizationId, List<String> scopes) {

    public boolean hasScope(String scope) {
        return scopes != null && scopes.contains(scope);
    }
}
