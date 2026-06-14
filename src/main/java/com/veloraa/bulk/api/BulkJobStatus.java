package com.veloraa.bulk.api;

public enum BulkJobStatus {
    RUNNING,
    /** Temporarily stopped (Gmail daily cap, low credits, or Gmail disconnected); auto-resumes. */
    PAUSED,
    DONE,
    CANCELLED,
    FAILED
}
