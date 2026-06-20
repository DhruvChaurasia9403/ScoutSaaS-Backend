package com.veloraa.org.internal;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

interface OrganizationMemberRepository extends JpaRepository<OrganizationMember, OrganizationMember.Key> {

    Optional<OrganizationMember> findByOrganizationIdAndUserId(UUID organizationId, UUID userId);

    List<OrganizationMember> findByUserId(UUID userId);

    List<OrganizationMember> findByOrganizationId(UUID organizationId);

    long countByOrganizationId(UUID organizationId);

    /** Member counts for many orgs in ONE query (avoids an N+1 over the org list). */
    @Query("select m.organizationId as orgId, count(m) as cnt from OrganizationMember m "
            + "where m.organizationId in :orgIds group by m.organizationId")
    List<OrgMemberCount> countByOrganizationIdIn(@Param("orgIds") Collection<UUID> orgIds);

    interface OrgMemberCount {
        UUID getOrgId();

        long getCnt();
    }
}
