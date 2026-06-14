package com.veloraa.bulk.internal;

enum BulkItemStatus {
    PENDING,
    /** Claimed by the worker and in flight (guards against double-send across restarts). */
    SENDING,
    SENT,
    SKIPPED,
    FAILED
}
