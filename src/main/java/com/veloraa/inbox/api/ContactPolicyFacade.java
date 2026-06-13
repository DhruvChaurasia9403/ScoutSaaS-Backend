package com.veloraa.inbox.api;

import java.time.Instant;
import java.util.UUID;

/**
 * Protects prospected business owners from cross-org over-contact on the shared
 * lead pool: a cooldown between different senders plus a distinct-sender cap.
 */
public interface ContactPolicyFacade {

    /** Throws {@code CONFLICT} if a cooldown/cap currently blocks this org from contacting the lead. */
    void assertCanContact(UUID leadId, UUID organizationId);

    /** Non-throwing status for the UI: whether blocked, why, when it clears, and when last contacted. */
    ContactStatus statusFor(UUID leadId, UUID organizationId);

    /** Record a successful send against the shared lead (upsert per org). */
    void recordContact(UUID leadId, UUID organizationId);

    record ContactStatus(boolean blocked, String reason, Instant retryAfter, Instant lastContactedAt) {
    }
}
