package com.veloraa.acquisition.api;

import java.time.Instant;
import java.util.UUID;

/** An outreach draft as returned to clients. */
public record OutreachView(
        UUID id,
        OutreachChannel channel,
        String subject,
        String body,
        String model,
        boolean edited,
        OutreachStatus status,
        Instant sentAt,
        Instant repliedAt,
        String replyFrom,
        String replySnippet,
        Instant createdAt,
        Instant updatedAt) {
}
