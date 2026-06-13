package com.veloraa.discovery.internal;

import com.veloraa.discovery.api.LeadStage;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

interface OrgLeadRepository extends JpaRepository<OrgLead, UUID> {

    boolean existsByOrganizationIdAndLeadId(UUID organizationId, UUID leadId);

    Optional<OrgLead> findByIdAndOrganizationId(UUID id, UUID organizationId);

    List<OrgLead> findByOrganizationIdOrderByCreatedAtDesc(UUID organizationId);

    List<OrgLead> findByOrganizationIdAndStageOrderByCreatedAtDesc(UUID organizationId, LeadStage stage);

    @Query("select ol.stage as stage, count(ol) as count from OrgLead ol "
            + "where ol.organizationId = :org group by ol.stage")
    List<StageCount> countByStage(@Param("org") UUID organizationId);

    /** Projection for the per-stage rollup. */
    interface StageCount {
        LeadStage getStage();

        long getCount();
    }
}
