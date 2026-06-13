package com.veloraa.org.api;

import java.util.Optional;
import java.util.UUID;

/**
 * Authorization checks for organization-scoped actions. Other modules call
 * {@link #require} at the top of an operation to enforce membership and role.
 */
public interface OrgAccessFacade {

    /** The user's role in the org, if they are a member. */
    Optional<OrgRole> roleOf(UUID organizationId, UUID userId);

    /**
     * Ensure the user is a member of the org with at least {@code minimum} role,
     * else throw a {@code FORBIDDEN} {@code AppException}.
     */
    void require(UUID organizationId, UUID userId, OrgRole minimum);
}
