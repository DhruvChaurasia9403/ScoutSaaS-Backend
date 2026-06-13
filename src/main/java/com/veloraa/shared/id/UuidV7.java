package com.veloraa.shared.id;

import com.github.f4b6a3.uuid.UuidCreator;

import java.util.UUID;

/**
 * Generates UUIDv7 identifiers (time-ordered, millisecond-precision Unix epoch).
 *
 * <p>UUIDv7 is index-friendly like a bigserial (values are roughly monotonic, so
 * B-tree inserts stay at the right edge and avoid page fragmentation) yet remains
 * non-enumerable and safe to expose in URLs. We generate IDs in the application
 * rather than via a Postgres extension so the schema stays portable across the
 * embedded local database and managed Postgres (Neon).
 */
public final class UuidV7 {

    private UuidV7() {
    }

    public static UUID generate() {
        return UuidCreator.getTimeOrderedEpoch();
    }
}
