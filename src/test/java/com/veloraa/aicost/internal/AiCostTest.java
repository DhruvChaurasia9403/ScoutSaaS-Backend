package com.veloraa.aicost.internal;

import com.veloraa.ai.api.GeminiClient;
import com.veloraa.aicost.api.AiUsageFacade;
import com.veloraa.credit.api.CreditFacade;
import com.veloraa.credit.api.CreditSource;
import com.veloraa.intelligence.api.IntelligenceFacade;
import com.veloraa.shared.error.AppException;
import com.veloraa.shared.error.ErrorCode;
import com.veloraa.shared.id.UuidV7;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

/** The per-org daily AI cap blocks further analysis once exhausted (Gemini stubbed). */
@SpringBootTest
@ActiveProfiles("local")
@TestPropertySource(properties = "veloraa.aicost.daily-limit=2")
class AiCostTest {

    private static final String ANALYSIS_JSON = """
            {"healthScore":40,"websiteScore":50,"seoScore":30,"mobileScore":40,"socialScore":20,
             "opportunityScore":80,"summary":"x","gaps":[],"recommendations":[]}
            """;

    @Autowired
    private IntelligenceFacade intelligence;
    @Autowired
    private CreditFacade credit;
    @Autowired
    private AiUsageFacade aiUsage;
    @Autowired
    private JdbcTemplate jdbc;

    @MockitoBean
    private GeminiClient gemini;

    @BeforeEach
    void reset() {
        jdbc.execute("TRUNCATE TABLE users CASCADE");
        jdbc.execute("TRUNCATE TABLE leads CASCADE");
        when(gemini.model()).thenReturn("gemini-test");
        when(gemini.generateJson(anyString())).thenReturn(ANALYSIS_JSON);
    }

    @Test
    void dailyAiLimitBlocksOnceExhausted() {
        Seed seed = seed();
        credit.grant(seed.orgId, 10, CreditSource.PURCHASE, null,
                Instant.now().plus(365, ChronoUnit.DAYS), null);

        intelligence.analyze(seed.orgId, seed.orgLeadId, seed.userId); // 1
        intelligence.analyze(seed.orgId, seed.orgLeadId, seed.userId); // 2 (limit = 2)

        assertThatThrownBy(() -> intelligence.analyze(seed.orgId, seed.orgLeadId, seed.userId))
                .isInstanceOfSatisfying(AppException.class,
                        e -> assertThat(e.code()).isEqualTo(ErrorCode.RATE_LIMITED));

        assertThat(aiUsage.usedToday(seed.orgId)).isEqualTo(2);
        // The blocked attempt happens before the hold, so credits are untouched (10 - 2 spent = 8).
        assertThat(credit.balance(seed.orgId)).isEqualTo(8);
    }

    private record Seed(UUID userId, UUID orgId, UUID orgLeadId) {
    }

    private Seed seed() {
        UUID userId = UuidV7.generate();
        String suffix = UUID.randomUUID().toString().substring(0, 12);
        jdbc.update("INSERT INTO users (id, google_sub, email, name) VALUES (?, ?, ?, ?)",
                userId, "sub-" + suffix, suffix + "@test.dev", "Test User");
        UUID orgId = UuidV7.generate();
        jdbc.update("INSERT INTO organizations (id, name, slug, is_personal, owner_id) VALUES (?, ?, ?, ?, ?)",
                orgId, "Org " + suffix, "org-" + suffix, true, userId);
        UUID leadId = UuidV7.generate();
        jdbc.update("INSERT INTO leads (id, name, dedupe_hash) VALUES (?, ?, ?)",
                leadId, "Biz", UUID.randomUUID().toString());
        UUID orgLeadId = UuidV7.generate();
        jdbc.update("INSERT INTO org_leads (id, organization_id, lead_id, stage) VALUES (?, ?, ?, ?)",
                orgLeadId, orgId, leadId, "NEW");
        return new Seed(userId, orgId, orgLeadId);
    }
}
