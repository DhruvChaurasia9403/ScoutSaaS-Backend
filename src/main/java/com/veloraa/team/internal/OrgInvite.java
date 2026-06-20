package com.veloraa.team.internal;

import com.veloraa.org.api.OrgRole;
import com.veloraa.shared.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/** A pending (or accepted) invitation for someone to join an organization. */
@Entity
@Table(name = "org_invites")
class OrgInvite extends BaseEntity {

    @Column(name = "organization_id", nullable = false, updatable = false)
    private UUID organizationId;

    @Column(name = "email", nullable = false)
    private String email;

    @Enumerated(EnumType.STRING)
    @Column(name = "org_role", nullable = false)
    private OrgRole role;

    @Column(name = "token_hash", nullable = false, updatable = false, unique = true)
    private String tokenHash;

    @Column(name = "invited_by")
    private UUID invitedBy;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "accepted_at")
    private Instant acceptedAt;

    protected OrgInvite() {
    }

    OrgInvite(UUID organizationId, String email, OrgRole role, String tokenHash, UUID invitedBy, Instant expiresAt) {
        this.organizationId = organizationId;
        this.email = email;
        this.role = role;
        this.tokenHash = tokenHash;
        this.invitedBy = invitedBy;
        this.expiresAt = expiresAt;
    }

    UUID getOrganizationId() {
        return organizationId;
    }

    String getEmail() {
        return email;
    }

    OrgRole getRole() {
        return role;
    }

    Instant getExpiresAt() {
        return expiresAt;
    }

    boolean isPending(Instant now) {
        return acceptedAt == null && expiresAt.isAfter(now);
    }

    void markAccepted(Instant when) {
        this.acceptedAt = when;
    }

    /** Rotate to a fresh token + extend expiry (re-issuing a shareable link; old link stops working). */
    void reissue(String newTokenHash, Instant newExpiresAt) {
        this.tokenHash = newTokenHash;
        this.expiresAt = newExpiresAt;
    }
}
