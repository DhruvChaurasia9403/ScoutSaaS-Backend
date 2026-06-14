package com.veloraa.bulk.api;

/** Pre-flight summary for the confirm dialog: how many leads, estimated credits, readiness. */
public record BulkPreview(int eligible, int estimatedCredits, boolean gmailConnected, int balance) {
}
