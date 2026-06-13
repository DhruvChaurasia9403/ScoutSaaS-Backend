package com.veloraa.discovery.internal;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Merges discovered businesses into the global lead pool (deduped) and attaches
 * them to an organization's working set. Runs in its own transaction; the (slow,
 * external) source call happens before this is invoked.
 */
@Service
class LeadIngestionService {

    private final LeadRepository leads;
    private final OrgLeadRepository orgLeads;

    LeadIngestionService(LeadRepository leads, OrgLeadRepository orgLeads) {
        this.leads = leads;
        this.orgLeads = orgLeads;
    }

    @Transactional
    IngestionResult ingest(UUID organizationId, String sourceName, List<DiscoveredBusiness> found) {
        int newGlobalLeads = 0;
        int addedToOrg = 0;

        for (DiscoveredBusiness business : found) {
            String hash = dedupeHash(business);
            Lead lead = leads.findByDedupeHash(hash).orElse(null);
            if (lead == null) {
                lead = toLead(business, sourceName, hash);
                leads.save(lead);
                newGlobalLeads++;
            }
            if (!orgLeads.existsByOrganizationIdAndLeadId(organizationId, lead.getId())) {
                orgLeads.save(new OrgLead(organizationId, lead.getId()));
                addedToOrg++;
            }
        }
        return new IngestionResult(found.size(), newGlobalLeads, addedToOrg);
    }

    private static Lead toLead(DiscoveredBusiness business, String sourceName, String hash) {
        Lead lead = new Lead(business.name(), hash);
        lead.setSourceRef(null);
        lead.setCategory(business.category());
        lead.setLocation(business.country(), business.state(), business.city(),
                business.address(), business.lat(), business.lng());
        lead.setContact(business.phone(), business.email(), business.website());
        lead.setSocials(new HashMap<>(business.socials()));
        Map<String, Object> detection = new HashMap<>();
        detection.put("hasWebsite", business.hasWebsite());
        lead.setDetection(detection);
        return lead;
    }

    private static String dedupeHash(DiscoveredBusiness business) {
        String basis = (nullToEmpty(business.name()) + "|"
                + nullToEmpty(business.city()) + "|"
                + nullToEmpty(business.country())).toLowerCase();
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(basis.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    record IngestionResult(int found, int newGlobalLeads, int addedToOrg) {
    }
}
