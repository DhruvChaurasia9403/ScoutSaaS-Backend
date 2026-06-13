package com.veloraa.crm.api;

import java.time.Instant;
import java.util.UUID;

/** A timeline entry for a lead. */
public record ActivityView(UUID id, CrmActivityType type, String summary, UUID actorUserId, Instant createdAt) {
}
