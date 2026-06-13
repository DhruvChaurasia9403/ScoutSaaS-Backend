package com.veloraa.intelligence.internal;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

interface LeadAnalysisRepository extends JpaRepository<LeadAnalysis, UUID> {

    Optional<LeadAnalysis> findFirstByOrgLeadIdOrderByCreatedAtDesc(UUID orgLeadId);

    long countByOrgLeadId(UUID orgLeadId);

    @Query("select count(distinct la.orgLeadId) from LeadAnalysis la where la.organizationId = :org")
    long countDistinctLeadsByOrganization(@Param("org") UUID organizationId);
}
