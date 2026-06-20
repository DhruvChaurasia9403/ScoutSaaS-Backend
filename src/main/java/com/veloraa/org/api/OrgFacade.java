package com.veloraa.org.api;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Public entry point for organization data and lifecycle. */
public interface OrgFacade {

    /** Create a personal organization for a new user and make them its OWNER. Returns the org id. */
    UUID createPersonalOrganization(UUID ownerUserId, String name, String slugSeed);

    /** All organizations the user belongs to, with their role in each. */
    List<OrgMembershipView> listMembershipsForUser(UUID userId);

    Optional<OrganizationView> getOrganization(UUID organizationId);

    /** Every organization, newest first (platform admin). */
    List<OrgAdminView> listAllOrganizations();

    /** Members of an organization and their roles (platform admin). */
    List<OrgMemberView> membersOf(UUID organizationId);

    /** How many members the organization currently has (drives seat-limit checks). */
    long memberCount(UUID organizationId);

    /** Add a user to an org in a role (idempotent: a no-op if already a member). Authz is the caller's job. */
    void addMember(UUID organizationId, UUID userId, OrgRole role);

    /** Remove a user from an org. Refuses to remove the OWNER. Authz is the caller's job. */
    void removeMember(UUID organizationId, UUID userId);

    /** Rename an organization (the display name). Authz is the caller's job. */
    void rename(UUID organizationId, String name);

    /** Change a member's role (never the OWNER's). Authz is the caller's job. */
    void changeMemberRole(UUID organizationId, UUID userId, OrgRole role);

    /** Assign a workspace-scoped display name to a member (null/blank clears it). Authz is the caller's job. */
    void setMemberDisplayName(UUID organizationId, UUID userId, String displayName);
}
