package com.veloraa.inbox.api;

import java.time.Instant;

/** A suppressed (do-not-email) recipient. */
public record SuppressionView(String email, String reason, Instant createdAt) {
}
