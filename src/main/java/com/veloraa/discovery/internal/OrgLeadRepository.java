package com.veloraa.discovery.internal;

import com.veloraa.discovery.api.LeadStage;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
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

    /**
     * A page of the org's leads, narrowed by any combination of optional filters.
     * Stage lives on the OrgLead; the niche category and the contact channels live on the
     * shared Lead, so those are matched via an EXISTS against the pool — which keeps the
     * result a clean OrgLead page. Every predicate is a no-op when its param is null:
     * <ul>
     *   <li>{@code noCategoryFilter=true} skips the category match ({@code categories} is then
     *       a non-empty placeholder so the {@code in} clause stays valid SQL);</li>
     *   <li>{@code hasEmail/hasPhone/hasWebsite} (nullable) match presence of a non-blank value;</li>
     *   <li>{@code city} (nullable) is a case-insensitive exact match.</li>
     * </ul>
     * Sort comes from the {@link Pageable}.
     */
    @Query(value = "select ol from OrgLead ol where ol.organizationId = :org "
            + "and (:stage is null or ol.stage = :stage) "
            + "and exists (select 1 from Lead l where l.id = ol.leadId "
            + "  and (:noCategoryFilter = true or lower(l.category) in :categories) "
            + "  and (:city is null or lower(l.city) = :city) "
            + "  and (:hasEmail is null "
            + "       or (:hasEmail = true and l.email is not null and l.email <> '') "
            + "       or (:hasEmail = false and (l.email is null or l.email = ''))) "
            + "  and (:hasPhone is null "
            + "       or (:hasPhone = true and l.phone is not null and l.phone <> '') "
            + "       or (:hasPhone = false and (l.phone is null or l.phone = ''))) "
            + "  and (:hasWebsite is null "
            + "       or (:hasWebsite = true and l.website is not null and l.website <> '') "
            + "       or (:hasWebsite = false and (l.website is null or l.website = ''))))",
            countQuery = "select count(ol) from OrgLead ol where ol.organizationId = :org "
            + "and (:stage is null or ol.stage = :stage) "
            + "and exists (select 1 from Lead l where l.id = ol.leadId "
            + "  and (:noCategoryFilter = true or lower(l.category) in :categories) "
            + "  and (:city is null or lower(l.city) = :city) "
            + "  and (:hasEmail is null "
            + "       or (:hasEmail = true and l.email is not null and l.email <> '') "
            + "       or (:hasEmail = false and (l.email is null or l.email = ''))) "
            + "  and (:hasPhone is null "
            + "       or (:hasPhone = true and l.phone is not null and l.phone <> '') "
            + "       or (:hasPhone = false and (l.phone is null or l.phone = ''))) "
            + "  and (:hasWebsite is null "
            + "       or (:hasWebsite = true and l.website is not null and l.website <> '') "
            + "       or (:hasWebsite = false and (l.website is null or l.website = ''))))")
    Page<OrgLead> findPageFiltered(@Param("org") UUID organizationId,
                                   @Param("stage") LeadStage stage,
                                   @Param("noCategoryFilter") boolean noCategoryFilter,
                                   @Param("categories") Collection<String> categories,
                                   @Param("city") String city,
                                   @Param("hasEmail") Boolean hasEmail,
                                   @Param("hasPhone") Boolean hasPhone,
                                   @Param("hasWebsite") Boolean hasWebsite,
                                   Pageable pageable);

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
