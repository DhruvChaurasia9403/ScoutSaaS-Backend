package com.veloraa.feedback.api;

import java.time.Instant;
import java.util.UUID;

/**
 * A user's product rating + review, as the admin console sees it. {@code published} is the
 * forward hook: today reviews are PRIVATE feedback; once the product is hosted, published ones
 * can be surfaced as public testimonials with no schema change.
 */
public record FeedbackView(
        UUID id,
        int rating,
        String comment,
        String userName,
        String userEmail,
        boolean published,
        Instant createdAt) {
}
