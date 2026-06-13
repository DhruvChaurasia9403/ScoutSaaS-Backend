package com.veloraa.discovery.internal;

import com.veloraa.discovery.api.DiscoveryFacade;
import com.veloraa.discovery.api.DiscoveryRequest;
import com.veloraa.discovery.api.DiscoverySummary;
import com.veloraa.discovery.api.LeadStage;
import com.veloraa.discovery.api.LeadStats;
import com.veloraa.discovery.api.LeadView;
import com.veloraa.shared.error.AppException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
class DiscoveryService implements DiscoveryFacade {

    private final LeadSourceAdapter source;
    private final LeadIngestionService ingestion;
    private final LeadRepository leads;
    private final OrgLeadRepository orgLeads;

    DiscoveryService(LeadSourceAdapter source, LeadIngestionService ingestion,
                     LeadRepository leads, OrgLeadRepository orgLeads) {
        this.source = source;
        this.ingestion = ingestion;
        this.leads = leads;
        this.orgLeads = orgLeads;
    }

    @Override
    public DiscoverySummary discover(UUID organizationId, DiscoveryRequest request) {
        // The source call is a slow external request, so it runs OUTSIDE any transaction;
        // persistence happens in LeadIngestionService's own transaction.
        List<DiscoveredBusiness> found = source.search(request);
        LeadIngestionService.IngestionResult result = ingestion.ingest(organizationId, source.sourceName(), found);
        return new DiscoverySummary(result.found(), result.newGlobalLeads(), result.addedToOrg());
    }

    @Override
    @Transactional(readOnly = true)
    public List<LeadView> listLeads(UUID organizationId, LeadStage stageFilter) {
        List<OrgLead> orgLeadList = stageFilter == null
                ? orgLeads.findByOrganizationIdOrderByCreatedAtDesc(organizationId)
                : orgLeads.findByOrganizationIdAndStageOrderByCreatedAtDesc(organizationId, stageFilter);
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
    public LeadStats leadStats(UUID organizationId) {
        Map<LeadStage, Long> byStage = new EnumMap<>(LeadStage.class);
        long total = 0;
        for (OrgLeadRepository.StageCount row : orgLeads.countByStage(organizationId)) {
            byStage.put(row.getStage(), row.getCount());
            total += row.getCount();
        }
        return new LeadStats(total, byStage);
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
                orgLead.getStage());
    }
}
