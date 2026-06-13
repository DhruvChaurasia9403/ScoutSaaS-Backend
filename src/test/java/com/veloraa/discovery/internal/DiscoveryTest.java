package com.veloraa.discovery.internal;

import com.veloraa.discovery.api.DiscoveryFacade;
import com.veloraa.discovery.api.DiscoveryRequest;
import com.veloraa.discovery.api.DiscoverySummary;
import com.veloraa.discovery.api.LeadView;
import com.veloraa.shared.id.UuidV7;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * Discovery persistence behaviour with a stubbed source (no real Overpass call):
 * dedupe into the global pool, per-org working copies, and cross-org reuse.
 */
@SpringBootTest
@ActiveProfiles("local")
class DiscoveryTest {

    @Autowired
    private DiscoveryFacade discovery;
    @Autowired
    private JdbcTemplate jdbc;

    @MockitoBean
    private LeadSourceAdapter source;

    @BeforeEach
    void reset() {
        jdbc.execute("TRUNCATE TABLE users CASCADE");  // clears orgs + org_leads
        jdbc.execute("TRUNCATE TABLE leads CASCADE");  // clears global pool + org_leads
        when(source.sourceName()).thenReturn("OSM");
    }

    private static DiscoveredBusiness business(String name, String website) {
        return new DiscoveredBusiness(name, "restaurant", "Country", null, "Metropolis",
                "1 Main St", 1.0, 2.0, null, null, website, Map.of());
    }

    private static DiscoveryRequest request() {
        return new DiscoveryRequest("Country", null, "Metropolis", null);
    }

    private UUID seedOrganization() {
        UUID userId = UuidV7.generate();
        // Random (v4) suffix: a UUIDv7 prefix is a timestamp, so two seeded in the
        // same millisecond would collide on google_sub/slug.
        String suffix = UUID.randomUUID().toString().substring(0, 12);
        jdbc.update("INSERT INTO users (id, google_sub, email, name) VALUES (?, ?, ?, ?)",
                userId, "sub-" + suffix, suffix + "@test.dev", "Test User");
        UUID orgId = UuidV7.generate();
        jdbc.update("INSERT INTO organizations (id, name, slug, is_personal, owner_id) VALUES (?, ?, ?, ?, ?)",
                orgId, "Org " + suffix, "org-" + suffix, true, userId);
        return orgId;
    }

    @Test
    void discoverPersistsDedupesAndScopesToOrg() {
        // "Alpha" appears twice (same name+city) -> one global lead.
        when(source.search(any())).thenReturn(List.of(
                business("Alpha", null), business("Beta", null), business("Alpha", null)));

        UUID orgA = seedOrganization();
        DiscoverySummary first = discovery.discover(orgA, request());
        assertThat(first.found()).isEqualTo(3);
        assertThat(first.newGlobalLeads()).isEqualTo(2);
        assertThat(first.addedToOrg()).isEqualTo(2);
        assertThat(discovery.listLeads(orgA, null)).hasSize(2);

        // Re-running for the same org adds nothing.
        DiscoverySummary again = discovery.discover(orgA, request());
        assertThat(again.newGlobalLeads()).isZero();
        assertThat(again.addedToOrg()).isZero();
        assertThat(discovery.listLeads(orgA, null)).hasSize(2);

        // A second org reuses the global pool but gets its own working copies.
        UUID orgB = seedOrganization();
        DiscoverySummary forB = discovery.discover(orgB, request());
        assertThat(forB.newGlobalLeads()).isZero();
        assertThat(forB.addedToOrg()).isEqualTo(2);
        assertThat(discovery.listLeads(orgB, null)).hasSize(2);
        assertThat(discovery.listLeads(orgA, null)).hasSize(2);
    }

    @Test
    void listLeadsCarriesWebsiteFlag() {
        when(source.search(any())).thenReturn(List.of(
                business("HasSite", "https://example.com"),
                business("NoSite", null)));

        UUID org = seedOrganization();
        discovery.discover(org, request());

        List<LeadView> leads = discovery.listLeads(org, null);
        assertThat(leads).hasSize(2);
        assertThat(leads).anyMatch(l -> l.hasWebsite() && "https://example.com".equals(l.website()));
        assertThat(leads).anyMatch(l -> !l.hasWebsite());
    }
}
