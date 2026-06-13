package com.veloraa.shared.domain;

import jakarta.persistence.Column;
import jakarta.persistence.MappedSuperclass;
import org.springframework.data.annotation.LastModifiedDate;

import java.time.Instant;

/**
 * Base class for mutable aggregate entities: a UUIDv7 primary key plus
 * {@code created_at} and {@code updated_at} audit timestamps.
 *
 * <p>Append-only tables (e.g. the credit ledger / lots) extend
 * {@link AbstractCreatedEntity} instead - they have no {@code updated_at} column.
 */
@MappedSuperclass
public abstract class BaseEntity extends AbstractCreatedEntity {

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
