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
}
