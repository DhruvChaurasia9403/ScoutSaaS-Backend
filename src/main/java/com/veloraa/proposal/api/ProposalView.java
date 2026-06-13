package com.veloraa.proposal.api;

import java.time.Instant;
import java.util.UUID;

/** A proposal as its owner (the org) sees it. {@code priceMinor} is in the smallest unit (paise for INR). */
public record ProposalView(
        UUID id,
        String title,
        ProposalContent content,
        long priceMinor,
        String currency,
        String model,
        ProposalStatus status,
        String shareToken,
        Instant sentAt,
        Instant createdAt,
        Instant updatedAt) {
}
