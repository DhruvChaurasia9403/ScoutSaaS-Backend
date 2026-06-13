package com.veloraa.crm.api;

import java.time.Instant;
import java.util.UUID;

/** A note on a lead. */
public record NoteView(UUID id, String body, UUID authorUserId, Instant createdAt) {
}
