package com.veloraa.org.internal;

import com.veloraa.org.api.OrgRole;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.io.Serializable;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Join row: which user belongs to which org, and in what role. Composite key. */
@Entity
@Table(name = "organization_members")
@IdClass(OrganizationMember.Key.class)
@EntityListeners(AuditingEntityListener.class)
public class OrganizationMember {

    @Id
    @Column(name = "organization_id", updatable = false)
    private UUID organizationId;

    @Id
    @Column(name = "user_id", updatable = false)
    private UUID userId;

    @Enumerated(EnumType.STRING)
    @Column(name = "org_role", nullable = false)
    private OrgRole orgRole;

    /** Workspace-scoped display name the owner can assign (falls back to the user's global name). */
    @Column(name = "display_name")
    private String displayName;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected OrganizationMember() {
    }

    public OrganizationMember(UUID organizationId, UUID userId, OrgRole orgRole) {
        this.organizationId = organizationId;
        this.userId = userId;
        this.orgRole = orgRole;
    }

    public UUID getOrganizationId() {
        return organizationId;
    }

    public UUID getUserId() {
        return userId;
    }

    public OrgRole getOrgRole() {
        return orgRole;
    }

    public void changeRole(OrgRole orgRole) {
        this.orgRole = orgRole;
    }

    public String getDisplayName() {
        return displayName;
    }

    public void setDisplayName(String displayName) {
        this.displayName = (displayName == null || displayName.isBlank()) ? null : displayName.trim();
    }

    /** Composite primary key (organization_id, user_id). */
    public static class Key implements Serializable {
        private UUID organizationId;
        private UUID userId;

        public Key() {
        }

        public Key(UUID organizationId, UUID userId) {
            this.organizationId = organizationId;
            this.userId = userId;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) {
                return true;
            }
            if (!(o instanceof Key key)) {
                return false;
            }
            return Objects.equals(organizationId, key.organizationId) && Objects.equals(userId, key.userId);
        }

        @Override
        public int hashCode() {
            return Objects.hash(organizationId, userId);
        }
    }
}
