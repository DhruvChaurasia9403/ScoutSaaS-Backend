package com.veloraa.discovery.internal;

import com.veloraa.discovery.api.LeadStage;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

interface OrgLeadRepository extends JpaRepository<OrgLead, UUID>, JpaSpecificationExecutor<OrgLead> {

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

    // Roster filtering (stage + niche category + contact channels + city) is built dynamically
    // with the Criteria API in OrgLeadSpecifications, so only the predicates actually requested
    // are emitted — no placeholder collections or all-null IN-clauses. See findAll(Specification, Pageable).

    /** Bulk-remove specific roster leads (DB FK cascade clears their analysis/outreach/notes/etc.). */
    @Modifying
    @Query("delete from OrgLead ol where ol.organizationId = :org and ol.id in :ids")
    int deleteByOrganizationIdAndIdIn(@Param("org") UUID organizationId, @Param("ids") Collection<UUID> ids);

    /** Bulk-remove every roster lead the org holds. */
    @Modifying
    @Query("delete from OrgLead ol where ol.organizationId = :org")
    int deleteAllByOrganizationId(@Param("org") UUID organizationId);

    /** Bulk-remove only the unsaved (un-starred) roster leads, keeping the shortlist intact. */
    @Modifying
    @Query("delete from OrgLead ol where ol.organizationId = :org and ol.saved = false")
    int deleteUnsavedByOrganizationId(@Param("org") UUID organizationId);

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
