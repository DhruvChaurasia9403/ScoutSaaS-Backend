package com.veloraa.team.internal;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

interface OrgInviteRepository extends JpaRepository<OrgInvite, UUID> {

    Optional<OrgInvite> findByTokenHash(String tokenHash);

    /** Pending (not-yet-accepted) invites for an org — newest first. */
    List<OrgInvite> findByOrganizationIdAndAcceptedAtIsNullOrderByCreatedAtDesc(UUID organizationId);

    /** How many invites are still outstanding (count toward the seat cap alongside members). */
    long countByOrganizationIdAndAcceptedAtIsNull(UUID organizationId);

    Optional<OrgInvite> findByIdAndOrganizationId(UUID id, UUID organizationId);
}
