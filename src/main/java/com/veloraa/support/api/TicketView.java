package com.veloraa.support.api;

import java.time.Instant;
import java.util.UUID;

public record TicketView(UUID id, String userEmail, UUID organizationId, String subject,
                         String description, String pageUrl, TicketStatus status, Instant createdAt) {
}
