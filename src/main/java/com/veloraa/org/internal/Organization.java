package com.veloraa.org.internal;

import com.veloraa.shared.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.util.UUID;

/**
 * A tenant. Every business row in the system belongs to one. Personal accounts
 * get an auto-created {@code personal} organization so there is never a
 * user-vs-org branch elsewhere.
 */
@Entity
@Table(name = "organizations")
public class Organization extends BaseEntity {

    @Column(name = "name", nullable = false)
    private String name;

    @Column(name = "slug", nullable = false, updatable = false)
    private String slug;

    @Column(name = "is_personal", nullable = false, updatable = false)
    private boolean personal;

    @Column(name = "owner_id", nullable = false)
    private UUID ownerId;

    protected Organization() {
    }

    public Organization(String name, String slug, boolean personal, UUID ownerId) {
        this.name = name;
        this.slug = slug;
        this.personal = personal;
        this.ownerId = ownerId;
    }

    public String getName() {
        return name;
    }

    public String getSlug() {
        return slug;
    }

    public boolean isPersonal() {
        return personal;
    }

    public UUID getOwnerId() {
        return ownerId;
    }

    public void rename(String name) {
        this.name = name;
    }
}
