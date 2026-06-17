package com.veloraa.discovery.internal;

import com.veloraa.credit.api.CreditFacade;
import com.veloraa.discovery.api.DiscoveryConfigView;
import com.veloraa.discovery.api.DiscoveryFacade;
import com.veloraa.discovery.api.DiscoveryRequest;
import com.veloraa.discovery.api.DiscoverySummary;
import com.veloraa.discovery.api.LeadDeleteScope;
import com.veloraa.discovery.api.LeadFilter;
import com.veloraa.discovery.api.LeadPage;
import com.veloraa.discovery.api.LeadStage;
import com.veloraa.discovery.api.LeadStats;
import com.veloraa.discovery.api.LeadView;
import com.veloraa.discovery.api.Niche;
import com.veloraa.shared.error.AppException;
import com.veloraa.shared.geo.GeoBucket;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.time.Instant;

@Service
class DiscoveryService implements DiscoveryFacade {

    private static final Logger log = LoggerFactory.getLogger(DiscoveryService.class);
    /** Reference type recorded on the credit ledger for a search hold. */
    private static final String SEARCH_REFERENCE = "DISCOVERY_SEARCH";
    private static final int MAX_PAGE_SIZE = 100;
    private static final int MAX_TRACKED_EMPTY_RUNS = 50_000;

    /**
     * Per-(org, city, niches) epoch-second of the last run that returned 0 NEW leads.
     * A repeat of an exhausted query within {@code emptyCooldown} is short-circuited so
     * it can't loop the slow external source for free. In-memory, per-instance, bounded
     * (mirrors RateLimitFilter — move to a shared store when we run multiple instances).
     */
    private final ConcurrentHashMap<String, Long> emptyRuns = new ConcurrentHashMap<>();

    private final LeadSourceAdapter source;
    private final LeadIngestionService ingestion;
    private final LeadRepository leads;
    private final OrgLeadRepository orgLeads;
    private final CreditFacade credit;
    private final DiscoveryProperties properties;
    private final com.veloraa.subscription.api.SubscriptionFacade subscriptions;

    DiscoveryService(LeadSourceAdapter source, LeadIngestionService ingestion,
                     LeadRepository leads, OrgLeadRepository orgLeads,
                     CreditFacade credit, DiscoveryProperties properties,
                     com.veloraa.subscription.api.SubscriptionFacade subscriptions) {
        this.source = source;
        this.ingestion = ingestion;
        this.leads = leads;
        this.orgLeads = orgLeads;
        this.credit = credit;
        this.properties = properties;
        this.subscriptions = subscriptions;
    }

    @Override
    public DiscoverySummary discover(UUID organizationId, DiscoveryRequest request) {
        String runKey = runKey(organizationId, request);
        long cooldownSeconds = properties.getEmptyCooldown() == null ? 0 : properties.getEmptyCooldown().toSeconds();
        if (cooldownSeconds > 0 && withinEmptyCooldown(runKey, cooldownSeconds)) {
            // This org searched this exact city+niches recently and it yielded nothing
            // new. Don't re-hit the slow external source (or hold credits) — there's
            // nothing to find yet; the roster is unchanged.
            return new DiscoverySummary(0, 0, 0);
        }

        // Roster cap (per plan): don't let an org hoard unlimited leads. Stop before any
        // credit hold or upstream call when the roster is full, and only ever top it up to the cap.
        int maxRoster = subscriptions.maxRoster(organizationId);
        long current = orgLeads.countByOrganizationId(organizationId);
        if (current >= maxRoster) {
            throw AppException.conflict("Your roster is full (" + maxRoster
                    + " leads). Remove some leads or upgrade your plan to discover more.");
        }
        int perRun = (int) Math.min(properties.getResultsPerRun(), maxRoster - current);

        int cost = properties.getSearchCost();
        if (cost <= 0) {
            // Search charging disabled by config: run without a hold.
            List<DiscoveredBusiness> found = source.search(request);
            LeadIngestionService.IngestionResult result = ingestion.ingest(
                    organizationId, source.sourceName(), found,
                    properties.getMaxOrgsPerLead(), perRun);
            recordRunOutcome(runKey, result.addedToOrg());
            return new DiscoverySummary(result.found(), result.newGlobalLeads(), result.addedToOrg());
        }
        // Reserve the search fee up front (this also enforces "can they afford it"
        // BEFORE we make the slow upstream call, so empty wallets can't spam it).
        UUID holdId = credit.hold(organizationId, cost, SEARCH_REFERENCE, null, null);
        try {
            // The source call is a slow external request, so it runs OUTSIDE any transaction;
            // persistence happens in LeadIngestionService's own transaction.
            List<DiscoveredBusiness> found = source.search(request);
            LeadIngestionService.IngestionResult result = ingestion.ingest(
                    organizationId, source.sourceName(), found,
                    properties.getMaxOrgsPerLead(), perRun);

            // Only charge for a run that actually delivered new leads; otherwise refund.
            if (result.addedToOrg() > 0) {
                credit.capture(holdId);
            } else {
                credit.release(holdId);
            }
            recordRunOutcome(runKey, result.addedToOrg());
            return new DiscoverySummary(result.found(), result.newGlobalLeads(), result.addedToOrg());
        } catch (RuntimeException failure) {
            credit.release(holdId); // never charge for a failed search
            if (!(failure instanceof AppException)) {
                // Unexpected (non-client) failure — log the stack trace for diagnosis.
                log.error("Unexpected discovery failure for org {}", organizationId, failure);
            }
            throw failure;
        }
    }

    /** True if this (org, query) had an empty run within the cooldown; clears stale markers. */
    private boolean withinEmptyCooldown(String runKey, long cooldownSeconds) {
        Long lastEmpty = emptyRuns.get(runKey);
        if (lastEmpty == null) {
            return false;
        }
        if (Instant.now().getEpochSecond() - lastEmpty >= cooldownSeconds) {
            emptyRuns.remove(runKey);
            return false;
        }
        return true;
    }

    /** A productive run clears any cooldown (so the next page is immediate); an empty run arms it. */
    private void recordRunOutcome(String runKey, int addedToOrg) {
        if (addedToOrg > 0) {
            emptyRuns.remove(runKey);
            return;
        }
        if (emptyRuns.size() > MAX_TRACKED_EMPTY_RUNS) {
            emptyRuns.clear(); // crude memory bound until there's a shared store
        }
        emptyRuns.put(runKey, Instant.now().getEpochSecond());
    }

    /** Stable key for a run: org + normalized geography + sorted, de-duped niche keys. */
    private static String runKey(UUID organizationId, DiscoveryRequest request) {
        String geo = (nullToEmpty(request.country()) + "|" + nullToEmpty(request.state())
                + "|" + nullToEmpty(request.city())).toLowerCase(Locale.ROOT);
        String niches = request.niches() == null ? "" : request.niches().stream()
                .filter(Objects::nonNull)
                .map(value -> value.toLowerCase(Locale.ROOT))
                .sorted()
                .distinct()
                .collect(Collectors.joining(","));
        return organizationId + "::" + geo + "::" + niches;
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    @Override
    public DiscoveryConfigView config() {
        return new DiscoveryConfigView(properties.getSearchCost(), properties.getResultsPerRun(),
                properties.getMaxOrgsPerLead());
    }

    @Override
    @Transactional(readOnly = true)
    public List<LeadView> listLeads(UUID organizationId, LeadStage stageFilter) {
        List<OrgLead> orgLeadList = stageFilter == null
                ? orgLeads.findByOrganizationIdOrderByCreatedAtDesc(organizationId)
                : orgLeads.findByOrganizationIdAndStageOrderByCreatedAtDesc(organizationId, stageFilter);
        return toViews(orgLeadList);
    }

    @Override
    @Transactional(readOnly = true)
    public LeadPage listLeads(UUID organizationId, LeadFilter filter, int page, int size) {
        LeadFilter f = filter == null ? new LeadFilter(null, null, null, null, null, null) : filter;
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        int safePage = Math.max(page, 0);
        PageRequest pageable = PageRequest.of(safePage, safeSize, Sort.by(Sort.Direction.DESC, "createdAt"));

        // A niche maps to several OSM category values (e.g. BAR_PUB -> bar, pub). When no niche
        // is chosen we pass a placeholder collection + the noCategoryFilter flag so the `in`
        // clause stays valid SQL but matches everything.
        Niche niche = (f.niche() == null || f.niche().isBlank()) ? null : Niche.fromKey(f.niche());
        boolean noCategoryFilter = niche == null;
        Set<String> categories = noCategoryFilter
                ? Set.of(" ") // never-matching placeholder; ignored because noCategoryFilter=true
                : Niche.acceptedValues(EnumSet.of(niche)).stream()
                        .map(v -> v.toLowerCase(Locale.ROOT)).collect(Collectors.toSet());
        String city = (f.city() == null || f.city().isBlank()) ? null : f.city().trim().toLowerCase(Locale.ROOT);

        Page<OrgLead> orgLeadPage = orgLeads.findPageFiltered(
                organizationId, f.stage(), noCategoryFilter, categories, city,
                f.hasEmail(), f.hasPhone(), f.hasWebsite(), pageable);
        List<LeadView> items = toViews(orgLeadPage.getContent());
        return LeadPage.of(items, safePage, safeSize, orgLeadPage.getTotalElements());
    }

    @Override
    @Transactional
    public void removeLead(UUID organizationId, UUID orgLeadId) {
        OrgLead orgLead = orgLeads.findByIdAndOrganizationId(orgLeadId, organizationId)
                .orElseThrow(() -> AppException.notFound("Lead not found: " + orgLeadId));
        orgLeads.delete(orgLead); // FK cascade removes its analysis / outreach / notes / followups / proposals
    }

    @Override
    @Transactional
    public int removeLeads(UUID organizationId, LeadDeleteScope scope, Collection<UUID> orgLeadIds) {
        // All three paths issue a single bulk DELETE; the DB's ON DELETE CASCADE clears each
        // lead's dependent analysis / outreach / notes / followups / proposals.
        return switch (scope) {
            case ALL -> orgLeads.deleteAllByOrganizationId(organizationId);
            case UNSAVED -> orgLeads.deleteUnsavedByOrganizationId(organizationId);
            case SELECTED -> (orgLeadIds == null || orgLeadIds.isEmpty())
                    ? 0
                    : orgLeads.deleteByOrganizationIdAndIdIn(organizationId, orgLeadIds);
        };
    }

    @Override
    @Transactional
    public void setSaved(UUID organizationId, UUID orgLeadId, boolean saved) {
        OrgLead orgLead = orgLeads.findByIdAndOrganizationId(orgLeadId, organizationId)
                .orElseThrow(() -> AppException.notFound("Lead not found: " + orgLeadId));
        orgLead.setSaved(saved, Instant.now());
    }

    @Override
    @Transactional(readOnly = true)
    public LeadPage listSavedLeads(UUID organizationId, int page, int size) {
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        int safePage = Math.max(page, 0);
        PageRequest pageable = PageRequest.of(safePage, safeSize, Sort.by(Sort.Direction.DESC, "savedAt"));
        Page<OrgLead> savedPage = orgLeads.findByOrganizationIdAndSavedIsTrue(organizationId, pageable);
        List<LeadView> items = toViews(savedPage.getContent());
        return LeadPage.of(items, safePage, safeSize, savedPage.getTotalElements());
    }

    @Override
    @Transactional(readOnly = true)
    public List<LeadView> listLeadsByIds(UUID organizationId, Collection<UUID> orgLeadIds) {
        if (orgLeadIds == null || orgLeadIds.isEmpty()) {
            return List.of();
        }
        return toViews(orgLeads.findByOrganizationIdAndIdIn(organizationId, orgLeadIds));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<LeadView> getLead(UUID organizationId, UUID orgLeadId) {
        return orgLeads.findByIdAndOrganizationId(orgLeadId, organizationId)
                .map(orgLead -> toView(orgLead, leads.findById(orgLead.getLeadId()).orElse(null)));
    }

    @Override
    @Transactional
    public void updateStage(UUID organizationId, UUID orgLeadId, LeadStage stage) {
        OrgLead orgLead = orgLeads.findByIdAndOrganizationId(orgLeadId, organizationId)
                .orElseThrow(() -> AppException.notFound("Lead not found: " + orgLeadId));
        orgLead.changeStage(stage);
    }

    @Override
    @Transactional(readOnly = true)
    public List<GeoBucket> leadGeoDistribution(int limit) {
        int safeLimit = Math.max(1, Math.min(limit, 1000));
        return leads.aggregateLeadGeo(safeLimit).stream().map(DiscoveryService::toGeoBucket).toList();
    }

    /** Map a [lat, lng, label, count] aggregate row to a GeoBucket. */
    static GeoBucket toGeoBucket(Object[] row) {
        return new GeoBucket(
                ((Number) row[0]).doubleValue(),
                ((Number) row[1]).doubleValue(),
                row[2] == null ? null : row[2].toString(),
                ((Number) row[3]).longValue());
    }

    @Override
    @Transactional(readOnly = true)
    public LeadStats leadStats(UUID organizationId) {
        Map<LeadStage, Long> byStage = new EnumMap<>(LeadStage.class);
        long total = 0;
        for (OrgLeadRepository.StageCount row : orgLeads.countByStage(organizationId)) {
            byStage.put(row.getStage(), row.getCount());
            total += row.getCount();
        }
        return new LeadStats(total, byStage);
    }

    /** Resolve a batch of org-leads to views, preserving order and skipping any whose global lead vanished. */
    private List<LeadView> toViews(List<OrgLead> orgLeadList) {
        if (orgLeadList.isEmpty()) {
            return List.of();
        }
        Map<UUID, Lead> leadsById = leads.findByIdIn(orgLeadList.stream().map(OrgLead::getLeadId).toList())
                .stream().collect(Collectors.toMap(Lead::getId, Function.identity()));
        return orgLeadList.stream()
                .map(orgLead -> toView(orgLead, leadsById.get(orgLead.getLeadId())))
                .filter(Objects::nonNull)
                .toList();
    }

    private static LeadView toView(OrgLead orgLead, Lead lead) {
        if (lead == null) {
            return null;
        }
        return new LeadView(
                orgLead.getId(),
                lead.getId(),
                lead.getName(),
                lead.getCategory(),
                lead.getCity(),
                lead.getCountry(),
                lead.getAddress(),
                lead.getPhone(),
                lead.getEmail(),
                lead.getWebsite(),
                lead.hasWebsite(),
                orgLead.getStage(),
                orgLead.isSaved());
    }
}
