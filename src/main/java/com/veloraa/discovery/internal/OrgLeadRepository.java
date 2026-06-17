package com.veloraa.discovery.internal;

import com.veloraa.discovery.api.LeadStage;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

interface OrgLeadRepository extends JpaRepository<OrgLead, UUID> {

    boolean existsByOrganizationIdAndLeadId(UUID organizationId, UUID leadId);

    /** How many leads this org holds in its roster (drives the per-plan roster cap). */
    long countByOrganizationId(UUID organizationId);

    /** Live count of how many orgs currently hold a single lead (the anti-spam ceiling check). */
    long countByLeadId(UUID leadId);

    Optional<OrgLead> findByIdAndOrganizationId(UUID id, UUID organizationId);

    List<OrgLead> findByOrganizationIdOrderByCreatedAtDesc(UUID organizationId);

    List<OrgLead> findByOrganizationIdAndStageOrderByCreatedAtDesc(UUID organizationId, LeadStage stage);

    List<OrgLead> findByOrganizationIdAndIdIn(UUID organizationId, Collection<UUID> ids);

    /** The org's saved (starred) leads — the Saved bucket. Sort comes from the {@link Pageable}. */
    Page<OrgLead> findByOrganizationIdAndSavedIsTrue(UUID organizationId, Pageable pageable);

    /** A page of the org's leads, optionally filtered by pipeline stage. Sort comes from the {@link Pageable}. */
    @Query(value = "select ol from OrgLead ol where ol.organizationId = :org "
            + "and (:stage is null or ol.stage = :stage)",
            countQuery = "select count(ol) from OrgLead ol where ol.organizationId = :org "
            + "and (:stage is null or ol.stage = :stage)")
    Page<OrgLead> findPage(@Param("org") UUID organizationId,
                           @Param("stage") LeadStage stage,
                           Pageable pageable);

    /**
     * A page of the org's leads whose global category is one of {@code categories}
     * (the lowercased OSM values of a chosen niche), optionally filtered by stage.
     * An EXISTS subquery against the pool keeps the result a clean OrgLead page.
     */
    @Query(value = "select ol from OrgLead ol where ol.organizationId = :org "
            + "and (:stage is null or ol.stage = :stage) "
            + "and exists (select 1 from Lead l where l.id = ol.leadId and lower(l.category) in :categories)",
            countQuery = "select count(ol) from OrgLead ol where ol.organizationId = :org "
            + "and (:stage is null or ol.stage = :stage) "
            + "and exists (select 1 from Lead l where l.id = ol.leadId and lower(l.category) in :categories)")
    Page<OrgLead> findPageByCategories(@Param("org") UUID organizationId,
                                       @Param("stage") LeadStage stage,
                                       @Param("categories") Collection<String> categories,
                                       Pageable pageable);

    @Query("select ol.stage as stage, count(ol) as count from OrgLead ol "
            + "where ol.organizationId = :org group by ol.stage")
    List<StageCount> countByStage(@Param("org") UUID organizationId);

    /** Lead ids among {@code ids} this org already holds (so a run never re-adds them). */
    @Query("select ol.leadId from OrgLead ol where ol.organizationId = :org and ol.leadId in :ids")
    List<UUID> findOwnedLeadIds(@Param("org") UUID organizationId, @Param("ids") Collection<UUID> ids);

    /**
     * How many distinct organizations currently hold each of {@code ids}. Drives the
     * anti-spam distribution: a lead at the per-lead org cap is no longer eligible.
     */
    @Query("select ol.leadId as leadId, count(ol.id) as count from OrgLead ol "
            + "where ol.leadId in :ids group by ol.leadId")
    List<LeadClaimCount> claimCounts(@Param("ids") Collection<UUID> ids);

    /** Projection for the per-stage rollup. */
    interface StageCount {
        LeadStage getStage();

        long getCount();
    }

    /** Projection for how many orgs hold a given lead. */
    interface LeadClaimCount {
        UUID getLeadId();

        long getCount();
    }
}
