package com.veloraa.intelligence.internal;

import com.veloraa.ai.api.GeminiClient;
import com.veloraa.credit.api.CreditFacade;
import com.veloraa.credit.api.CreditSource;
import com.veloraa.intelligence.api.AnalysisView;
import com.veloraa.intelligence.api.IntelligenceFacade;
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
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

/**
 * Credit-gated analysis. Uses no-website leads so {@link SiteFetcher} returns
 * immediately (no real network), and a stubbed Gemini so no real API call.
 */
@SpringBootTest
@ActiveProfiles("local")
class IntelligenceTest {

    private static final String VALID_JSON = """
            {"healthScore":42,"websiteScore":50,"seoScore":30,"mobileScore":40,"socialScore":20,
             "opportunityScore":80,"summary":"Weak digital presence.",
             "gaps":[{"severity":"high","text":"No website"}],
             "recommendations":[{"solution":"Build a site","rationale":"No web presence","complexity":"M"}]}
            """;

    @Autowired
    private IntelligenceFacade intelligence;
    @Autowired
    private CreditFacade credit;
    @Autowired
    private LeadAnalysisRepository analyses;
    @Autowired
    private JdbcTemplate jdbc;

    @MockitoBean
    private GeminiClient gemini;

    @BeforeEach
    void reset() {
        jdbc.execute("TRUNCATE TABLE users CASCADE");
        jdbc.execute("TRUNCATE TABLE leads CASCADE");
        when(gemini.model()).thenReturn("gemini-test");
        when(gemini.generateJson(anyString())).thenReturn(VALID_JSON);
    }

    @Test
    void analyzeChargesOneCreditAndPersists() {
        Seed seed = seedOrgWithLead();
        credit.grant(seed.orgId, 5, CreditSource.PURCHASE, null, far(), null);

        AnalysisView view = intelligence.analyze(seed.orgId, seed.orgLeadId, seed.userId);

        assertThat(view.healthScore()).isEqualTo(42);
        assertThat(view.opportunityScore()).isEqualTo(80);
        assertThat(view.gaps()).hasSize(1);
        assertThat(credit.balance(seed.orgId)).isEqualTo(4); // charged exactly 1 (captured)
        assertThat(analyses.countByOrgLeadId(seed.orgLeadId)).isEqualTo(1);
        assertThat(intelligence.latestAnalysis(seed.orgId, seed.orgLeadId)).isPresent();
    }

    @Test
    void analyzeRefundsCreditWhenGeminiFails() {
        Seed seed = seedOrgWithLead();
        credit.grant(seed.orgId, 5, CreditSource.PURCHASE, null, far(), null);
        when(gemini.generateJson(anyString())).thenThrow(AppException.upstream("Gemini down"));

        assertThatThrownBy(() -> intelligence.analyze(seed.orgId, seed.orgLeadId, seed.userId))
                .isInstanceOf(AppException.class);

        assertThat(credit.balance(seed.orgId)).isEqualTo(5); // fully refunded (released)
        assertThat(analyses.countByOrgLeadId(seed.orgLeadId)).isZero();
    }

    @Test
    void analyzeFailsWithoutCredits() {
        Seed seed = seedOrgWithLead(); // no credits granted
        assertThatThrownBy(() -> intelligence.analyze(seed.orgId, seed.orgLeadId, seed.userId))
                .isInstanceOf(AppException.class);
        assertThat(analyses.countByOrgLeadId(seed.orgLeadId)).isZero();
    }

    private static Instant far() {
        return Instant.now().plus(365, ChronoUnit.DAYS);
    }

    private record Seed(UUID userId, UUID orgId, UUID orgLeadId) {
    }

    private Seed seedOrgWithLead() {
        UUID userId = UuidV7.generate();
        String suffix = UUID.randomUUID().toString().substring(0, 12);
        jdbc.update("INSERT INTO users (id, google_sub, email, name) VALUES (?, ?, ?, ?)",
                userId, "sub-" + suffix, suffix + "@test.dev", "Test User");
        UUID orgId = UuidV7.generate();
        jdbc.update("INSERT INTO organizations (id, name, slug, is_personal, owner_id) VALUES (?, ?, ?, ?, ?)",
                orgId, "Org " + suffix, "org-" + suffix, true, userId);
        UUID leadId = UuidV7.generate();
        jdbc.update("INSERT INTO leads (id, name, dedupe_hash) VALUES (?, ?, ?)",
                leadId, "No-Website Biz", UUID.randomUUID().toString());
        UUID orgLeadId = UuidV7.generate();
        jdbc.update("INSERT INTO org_leads (id, organization_id, lead_id, stage) VALUES (?, ?, ?, ?)",
                orgLeadId, orgId, leadId, "NEW");
        return new Seed(userId, orgId, orgLeadId);
    }
}
