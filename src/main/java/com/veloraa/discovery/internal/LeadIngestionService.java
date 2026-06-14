package com.veloraa.discovery.internal;

import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Merges discovered businesses into the global lead pool (deduped) and attaches a
 * fair, bounded slice of them to an organization's working set. Runs in its own
 * transaction; the (slow, external) source call happens before this is invoked.
 *
 * <p>Two policies make the shared pool safe and fair:
 * <ol>
 *   <li><b>Contact filter</b> - a business with no email, phone, or website is never
 *       attached (you can't work a lead you can't reach).</li>
 *   <li><b>Anti-spam distribution</b> - a lead is handed to at most
 *       {@code maxOrgsPerLead} organizations ever; within a run we prefer the
 *       least-claimed leads and break ties with a per-org rotation, so different
 *       orgs searching the same city get different businesses and no single business
 *       is flooded by everyone at once. Each run attaches at most
 *       {@code resultsPerRun} new leads.</li>
 * </ol>
 */
@Service
class LeadIngestionService {

    private final LeadRepository leads;
    private final OrgLeadRepository orgLeads;
    private final EntityManager entityManager;

    LeadIngestionService(LeadRepository leads, OrgLeadRepository orgLeads, EntityManager entityManager) {
        this.leads = leads;
        this.orgLeads = orgLeads;
        this.entityManager = entityManager;
    }

    @Transactional
    IngestionResult ingest(UUID organizationId, String sourceName, List<DiscoveredBusiness> found,
                           int maxOrgsPerLead, int resultsPerRun) {
        // 1. Keep only businesses we could actually contact.
        List<DiscoveredBusiness> contactable = found.stream().filter(DiscoveredBusiness::hasContact).toList();

        // 2. Upsert into the global pool, deduping within this batch (same name+city seen twice -> one lead).
        int newGlobalLeads = 0;
        Map<UUID, Lead> candidates = new LinkedHashMap<>();
        for (DiscoveredBusiness business : contactable) {
            String hash = dedupeHash(business);
            Lead lead = leads.findByDedupeHash(hash).orElse(null);
            if (lead == null) {
                lead = leads.save(toLead(business, sourceName, hash));
                newGlobalLeads++;
            }
            candidates.putIfAbsent(lead.getId(), lead);
        }
        if (candidates.isEmpty()) {
            return new IngestionResult(found.size(), newGlobalLeads, 0);
        }

        // 3. Drop leads this org already holds.
        Collection<UUID> candidateIds = candidates.keySet();
        Set<UUID> owned = new HashSet<>(orgLeads.findOwnedLeadIds(organizationId, candidateIds));

        // 4. How many orgs already hold each candidate (the anti-spam ceiling).
        Map<UUID, Long> claims = new HashMap<>();
        for (OrgLeadRepository.LeadClaimCount count : orgLeads.claimCounts(candidateIds)) {
            claims.put(count.getLeadId(), count.getCount());
        }

        // 5. Eligible = not owned and below the per-lead cap, ordered for fair distribution.
        List<UUID> eligible = candidateIds.stream()
                .filter(id -> !owned.contains(id))
                .filter(id -> claims.getOrDefault(id, 0L) < maxOrgsPerLead)
                .sorted(Comparator
                        .comparingLong((UUID id) -> claims.getOrDefault(id, 0L))
                        .thenComparingInt(id -> rotation(id, organizationId)))
                .limit(Math.max(0, resultsPerRun))
                .toList();

        // 6. Attach the slice — enforcing the per-lead org cap ATOMICALLY. The eligibility
        // filter above reads claim counts that a concurrent discovery may not have committed
        // yet, so it is only a best-effort pre-selection. Before each insert we take a
        // Postgres transaction-level advisory lock keyed on the lead and re-check the LIVE
        // count under it: concurrent claimants of the SAME lead serialize on that lock, so
        // the ceiling cannot be blown past by a race. Locks are taken in id order to avoid
        // deadlocks between two runs that share more than one candidate.
        int attached = 0;
        for (UUID leadId : eligible.stream().sorted().toList()) {
            lockLead(leadId);
            if (orgLeads.countByLeadId(leadId) >= maxOrgsPerLead) {
                continue; // filled up since we picked the slice
            }
            if (orgLeads.existsByOrganizationIdAndLeadId(organizationId, leadId)) {
                continue; // defensive: already ours
            }
            orgLeads.save(new OrgLead(organizationId, leadId));
            attached++;
        }
        return new IngestionResult(found.size(), newGlobalLeads, attached);
    }

    /**
     * Postgres transaction-level advisory lock keyed on a lead id, auto-released at
     * commit/rollback. Serializes concurrent claimants of the same lead so the per-lead
     * org cap is enforced without a check-then-insert race. Different leads don't contend.
     */
    private void lockLead(UUID leadId) {
        long key = leadId.getMostSignificantBits() ^ leadId.getLeastSignificantBits();
        // pg_advisory_xact_lock returns void; wrap it in a derived table so the result set
        // is a plain integer (Hibernate 6 can't map a bare void-returning function). The
        // VOLATILE lock function still executes when the subquery is evaluated.
        entityManager.createNativeQuery("SELECT 1 FROM (SELECT pg_advisory_xact_lock(:key)) AS lock_acquired")
                .setParameter("key", key)
                .getSingleResult();
    }

    /**
     * A deterministic per-(lead, org) tie-breaker. Among leads with equal claim
     * counts, two different orgs sort them differently, so each org's capped slice is
     * a different subset of the city - they aren't all handed the same businesses.
     */
    private static int rotation(UUID leadId, UUID organizationId) {
        return leadId.hashCode() * 31 + organizationId.hashCode();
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
