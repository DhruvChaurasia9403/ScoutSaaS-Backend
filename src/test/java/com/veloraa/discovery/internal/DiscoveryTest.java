package com.veloraa.discovery.internal;

import com.veloraa.credit.api.CreditFacade;
import com.veloraa.credit.api.CreditSource;
import com.veloraa.discovery.api.DiscoveryFacade;
import com.veloraa.discovery.api.DiscoveryRequest;
import com.veloraa.discovery.api.DiscoverySummary;
import com.veloraa.discovery.api.LeadFilter;
import com.veloraa.discovery.api.LeadPage;
import com.veloraa.discovery.api.LeadView;
import com.veloraa.shared.error.AppException;
import com.veloraa.shared.id.UuidV7;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * Discovery behaviour with a stubbed source (no real Overpass call): dedupe into the
 * global pool, per-org working copies, the contact-info filter, credit-for-search
 * (charge on results, refund on empty), and the anti-spam distribution caps.
 */
@SpringBootTest
@ActiveProfiles("local")
class DiscoveryTest {

    private static final int SEARCH_COST = 2; // veloraa.discovery.search-cost default

    @Autowired
    private DiscoveryFacade discovery;
    @Autowired
    private CreditFacade credit;
    @Autowired
    private JdbcTemplate jdbc;

    @MockitoBean
    private LeadSourceAdapter source;

    @BeforeEach
    void reset() {
        jdbc.execute("TRUNCATE TABLE users CASCADE");  // clears orgs + org_leads + wallets
        jdbc.execute("TRUNCATE TABLE leads CASCADE");  // clears global pool + org_leads
        when(source.sourceName()).thenReturn("OSM");
    }

    /** A contactable business (has a phone) unless overridden. */
    private static DiscoveredBusiness business(String name, String website) {
        return new DiscoveredBusiness(name, "restaurant", "Country", null, "Metropolis",
                "1 Main St", 1.0, 2.0, "+1 555 0100", null, website, Map.of());
    }

    private static DiscoveredBusiness contactless(String name) {
        return new DiscoveredBusiness(name, "restaurant", "Country", null, "Metropolis",
                "1 Main St", 1.0, 2.0, null, null, null, Map.of());
    }

    private static DiscoveryRequest request() {
        return new DiscoveryRequest("Country", null, "Metropolis", List.of("RESTAURANT"));
    }

    private UUID seedOrganization() {
        UUID userId = UuidV7.generate();
        String suffix = UUID.randomUUID().toString().substring(0, 12);
        jdbc.update("INSERT INTO users (id, google_sub, email, name) VALUES (?, ?, ?, ?)",
                userId, "sub-" + suffix, suffix + "@test.dev", "Test User");
        UUID orgId = UuidV7.generate();
        jdbc.update("INSERT INTO organizations (id, name, slug, is_personal, owner_id) VALUES (?, ?, ?, ?, ?)",
                orgId, "Org " + suffix, "org-" + suffix, true, userId);
        return orgId;
    }

    private UUID seedFundedOrg(int credits) {
        UUID orgId = seedOrganization();
        credit.grant(orgId, credits, CreditSource.ADMIN, null,
                Instant.now().plus(365, ChronoUnit.DAYS), null);
        return orgId;
    }

    @Test
    void discoverPersistsDedupesAndScopesToOrg() {
        // "Alpha" appears twice (same name+city) -> one global lead.
        when(source.search(any())).thenReturn(List.of(
                business("Alpha", null), business("Beta", null), business("Alpha", null)));

        UUID orgA = seedFundedOrg(50);
        DiscoverySummary first = discovery.discover(orgA, request());
        assertThat(first.found()).isEqualTo(3);
        assertThat(first.newGlobalLeads()).isEqualTo(2);
        assertThat(first.addedToOrg()).isEqualTo(2);
        assertThat(discovery.listLeads(orgA, null)).hasSize(2);
        assertThat(credit.balance(orgA)).isEqualTo(50 - SEARCH_COST); // charged once

        // Re-running for the same org adds nothing -> the fee is refunded.
        DiscoverySummary again = discovery.discover(orgA, request());
        assertThat(again.newGlobalLeads()).isZero();
        assertThat(again.addedToOrg()).isZero();
        assertThat(discovery.listLeads(orgA, null)).hasSize(2);
        assertThat(credit.balance(orgA)).isEqualTo(50 - SEARCH_COST); // unchanged: refunded

        // A second org reuses the global pool but gets its own working copies.
        UUID orgB = seedFundedOrg(50);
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
                business("NoSite", null))); // still contactable via phone

        UUID org = seedFundedOrg(50);
        discovery.discover(org, request());

        List<LeadView> leads = discovery.listLeads(org, null);
        assertThat(leads).hasSize(2);
        assertThat(leads).anyMatch(l -> l.hasWebsite() && "https://example.com".equals(l.website()));
        assertThat(leads).anyMatch(l -> !l.hasWebsite());
    }

    @Test
    void contactlessBusinessesAreFilteredOut() {
        when(source.search(any())).thenReturn(List.of(
                business("Reachable", "https://reach.me"),
                contactless("NoContact"),
                contactless("AlsoNoContact")));

        UUID org = seedFundedOrg(50);
        DiscoverySummary summary = discovery.discover(org, request());

        assertThat(summary.found()).isEqualTo(3);   // raw source count preserved
        assertThat(summary.addedToOrg()).isEqualTo(1); // only the reachable one
        assertThat(discovery.listLeads(org, null)).singleElement()
                .satisfies(l -> assertThat(l.name()).isEqualTo("Reachable"));
    }

    @Test
    void searchIsBlockedWhenOutOfCredits() {
        when(source.search(any())).thenReturn(List.of(business("Alpha", "https://a.io")));
        UUID broke = seedFundedOrg(1); // search costs 2

        assertThatThrownBy(() -> discovery.discover(broke, request()))
                .isInstanceOf(AppException.class);
        assertThat(discovery.listLeads(broke, null)).isEmpty();
        assertThat(credit.balance(broke)).isEqualTo(1); // nothing held/charged
    }

    @Test
    void distributionCapsHowManyOrgsHoldALead() {
        when(source.search(any())).thenReturn(List.of(business("Popular", "https://popular.biz")));

        // Default max-orgs-per-lead = 3: the first three orgs get the lead, the fourth does not.
        for (int i = 0; i < 3; i++) {
            UUID org = seedFundedOrg(50);
            assertThat(discovery.discover(org, request()).addedToOrg()).isEqualTo(1);
        }
        UUID fourth = seedFundedOrg(50);
        DiscoverySummary capped = discovery.discover(fourth, request());
        assertThat(capped.addedToOrg()).isZero();          // over the cap -> not handed out
        assertThat(credit.balance(fourth)).isEqualTo(50);  // and the fee was refunded
    }

    @Test
    void savedBucketTracksStarredLeads() {
        when(source.search(any())).thenReturn(List.of(
                business("Keep", "https://keep.me"), business("Skip", "https://skip.me")));
        UUID org = seedFundedOrg(50);
        discovery.discover(org, request());

        List<LeadView> all = discovery.listLeads(org, null);
        assertThat(all).allMatch(l -> !l.saved());                       // nothing saved yet
        assertThat(discovery.listSavedLeads(org, 0, 20).items()).isEmpty();

        UUID keepId = all.stream().filter(l -> "Keep".equals(l.name()))
                .findFirst().orElseThrow().orgLeadId();
        discovery.setSaved(org, keepId, true);

        LeadPage saved = discovery.listSavedLeads(org, 0, 20);
        assertThat(saved.items()).singleElement().satisfies(l -> {
            assertThat(l.name()).isEqualTo("Keep");
            assertThat(l.saved()).isTrue();
        });
        assertThat(discovery.getLead(org, keepId).orElseThrow().saved()).isTrue();

        // Unstarring removes it from the bucket and clears the flag.
        discovery.setSaved(org, keepId, false);
        assertThat(discovery.listSavedLeads(org, 0, 20).items()).isEmpty();
        assertThat(discovery.getLead(org, keepId).orElseThrow().saved()).isFalse();
    }

    @Test
    void runIsCappedAtResultsPerRun() {
        List<DiscoveredBusiness> many = new ArrayList<>();
        for (int i = 0; i < 25; i++) {
            many.add(business("Biz-" + i, "https://biz" + i + ".com"));
        }
        when(source.search(any())).thenReturn(many);

        UUID org = seedFundedOrg(50);
        DiscoverySummary summary = discovery.discover(org, request());
        assertThat(summary.found()).isEqualTo(25);
        assertThat(summary.addedToOrg()).isEqualTo(20); // results-per-run default

        // The roster paginates the capped set 20 at a time.
        LeadPage firstPage = discovery.listLeads(org, (LeadFilter) null, 0, 20);
        assertThat(firstPage.items()).hasSize(20);
        assertThat(firstPage.total()).isEqualTo(20);
        assertThat(firstPage.hasMore()).isFalse();
    }

    @Test
    void listLeadsFiltersByContactChannelsNicheAndCity() {
        // One restaurant with email + website; one with only a phone. Both are contactable.
        DiscoveredBusiness withEmail = new DiscoveredBusiness(
                "Emailco", "restaurant", "Country", null, "Metropolis", "1 Main St",
                1.0, 2.0, "+1 555 0100", "hi@emailco.com", "https://emailco.com", Map.of());
        when(source.search(any())).thenReturn(List.of(withEmail, business("Phoneco", null)));

        UUID org = seedFundedOrg(50);
        assertThat(discovery.discover(org, request()).addedToOrg()).isEqualTo(2);

        // Contact-channel filters.
        assertThat(page(org, new LeadFilter(null, null, true, null, null, null, null)))
                .extracting(LeadView::name).containsExactly("Emailco");
        assertThat(page(org, new LeadFilter(null, null, false, null, null, null, null)))
                .extracting(LeadView::name).containsExactly("Phoneco");
        assertThat(page(org, new LeadFilter(null, null, null, null, true, null, null)))
                .extracting(LeadView::name).containsExactly("Emailco");
        // City is matched case-insensitively.
        assertThat(page(org, new LeadFilter(null, null, null, null, null, "metropolis", null))).hasSize(2);
        assertThat(page(org, new LeadFilter(null, null, null, null, null, "Nowhere", null))).isEmpty();
        // Niche maps to OSM categories: RESTAURANT covers both; CAFE matches neither.
        assertThat(page(org, new LeadFilter(null, "RESTAURANT", null, null, null, null, null))).hasSize(2);
        assertThat(page(org, new LeadFilter(null, "CAFE", null, null, null, null, null))).isEmpty();
    }

    private List<LeadView> page(UUID org, LeadFilter filter) {
        return discovery.listLeads(org, filter, 0, 20).items();
    }
}
