package com.veloraa.bulk.api;

import java.time.Instant;
import java.util.UUID;

public record BulkJobView(UUID id, BulkJobStatus status, int total, int sent, int skipped, int failed,
                          String pauseReason, Instant createdAt, Instant finishedAt) {
}
