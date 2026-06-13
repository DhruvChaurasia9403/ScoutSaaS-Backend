package com.veloraa.proposal.internal;

import com.veloraa.ai.api.GeminiClient;
import com.veloraa.credit.api.CreditFacade;
import com.veloraa.credit.api.CreditSource;
import com.veloraa.proposal.api.ProposalContent;
import com.veloraa.proposal.api.ProposalFacade;
import com.veloraa.proposal.api.ProposalStatus;
import com.veloraa.proposal.api.ProposalView;
import com.veloraa.proposal.api.PublicProposalView;
import com.veloraa.shared.error.AppException;
import com.veloraa.shared.error.ErrorCode;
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
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

/** Proposals: credit-gated generation grounded in the analysis, edit, share token, public read, status. */
@SpringBootTest
@ActiveProfiles("local")
class ProposalTest {

    private static final String VALID_JSON = """
            {"title":"Website revamp for Test Biz",
             "summary":"Your site lacks HTTPS and isn't mobile-friendly; I propose a lightweight rebuild.",
             "problems":["No HTTPS","Not mobile-friendly","No structured data"],
             "scope":[{"title":"Secure + migrate","detail":"Add TLS and fix mixed content."},
                      {"title":"Responsive rebuild","detail":"Mobile-first layout."}],
             "deliverables":["HTTPS site","Mobile-responsive pages","Basic SEO"],
             "timeline":"Phase 1 in weeks 1-2, launch by week 4."}
            """;

    @Autowired
    private ProposalFacade proposals;
    @Autowired
    private CreditFacade credit;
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
    void generateChargesOneCreditAndPersistsGroundedContent() {
        Seed seed = seed(true);
        credit.grant(seed.orgId, 5, CreditSource.PURCHASE, null, far(), null);

        ProposalView view = proposals.generate(seed.orgId, seed.orgLeadId, seed.userId);

        assertThat(view.status()).isEqualTo(ProposalStatus.DRAFT);
        assertThat(view.title()).contains("Test Biz");
        assertThat(view.content().scope()).hasSize(2);
        assertThat(view.content().problems()).contains("No HTTPS");
        assertThat(view.shareToken()).isNull();
        assertThat(credit.balance(seed.orgId)).isEqualTo(4);
    }

    @Test
    void generateRequiresAnAnalysisFirst() {
        Seed seed = seed(false); // no analysis
        credit.grant(seed.orgId, 5, CreditSource.PURCHASE, null, far(), null);

        assertThatThrownBy(() -> proposals.generate(seed.orgId, seed.orgLeadId, seed.userId))
                .isInstanceOfSatisfying(AppException.class,
                        e -> assertThat(e.code()).isEqualTo(ErrorCode.VALIDATION_ERROR));
        assertThat(credit.balance(seed.orgId)).isEqualTo(5); // not charged
    }

    @Test
    void failedGenerationRefundsTheCredit() {
        Seed seed = seed(true);
        credit.grant(seed.orgId, 5, CreditSource.PURCHASE, null, far(), null);
        when(gemini.generateJson(anyString())).thenThrow(new RuntimeException("Gemini down"));

        assertThatThrownBy(() -> proposals.generate(seed.orgId, seed.orgLeadId, seed.userId))
                .isInstanceOf(AppException.class);
        assertThat(credit.balance(seed.orgId)).isEqualTo(5); // refunded
    }

    @Test
    void updateEditsTitlePriceAndContent() {
        Seed seed = seed(true);
        credit.grant(seed.orgId, 5, CreditSource.PURCHASE, null, far(), null);
        ProposalView view = proposals.generate(seed.orgId, seed.orgLeadId, seed.userId);
        ProposalContent edited = new ProposalContent("Edited summary", List.of("Problem A"),
                List.of(new ProposalContent.ScopeItem("Item", "Detail")), List.of("Deliverable"), "2 weeks");

        ProposalView updated = proposals.update(seed.orgId, view.id(), "Custom Title", edited, 5_000_000L, "INR");

        assertThat(updated.title()).isEqualTo("Custom Title");
        assertThat(updated.priceMinor()).isEqualTo(5_000_000L);
        assertThat(updated.content().summary()).isEqualTo("Edited summary");
    }

    @Test
    void shareMintsATokenMarksSentAndIsPubliclyReadable() {
        Seed seed = seed(true);
        credit.grant(seed.orgId, 5, CreditSource.PURCHASE, null, far(), null);
        ProposalView view = proposals.generate(seed.orgId, seed.orgLeadId, seed.userId);

        ProposalView shared = proposals.share(seed.orgId, view.id());

        assertThat(shared.shareToken()).isNotBlank();
        assertThat(shared.status()).isEqualTo(ProposalStatus.SENT);
        assertThat(shared.sentAt()).isNotNull();

        Optional<PublicProposalView> publicView = proposals.getByShareToken(shared.shareToken());
        assertThat(publicView).isPresent();
        assertThat(publicView.get().title()).isEqualTo(shared.title());
        assertThat(publicView.get().content().deliverables()).contains("HTTPS site");
    }

    @Test
    void setStatusTracksTheOutcome() {
        Seed seed = seed(true);
        credit.grant(seed.orgId, 5, CreditSource.PURCHASE, null, far(), null);
        ProposalView view = proposals.generate(seed.orgId, seed.orgLeadId, seed.userId);

        ProposalView accepted = proposals.setStatus(seed.orgId, view.id(), ProposalStatus.ACCEPTED);

        assertThat(accepted.status()).isEqualTo(ProposalStatus.ACCEPTED);
    }

    private static Instant far() {
        return Instant.now().plus(365, ChronoUnit.DAYS);
    }

    private record Seed(UUID userId, UUID orgId, UUID orgLeadId) {
    }

    private Seed seed(boolean withAnalysis) {
        UUID userId = UuidV7.generate();
        String suffix = UUID.randomUUID().toString().substring(0, 12);
        jdbc.update("INSERT INTO users (id, google_sub, email, name) VALUES (?, ?, ?, ?)",
                userId, "sub-" + suffix, suffix + "@test.dev", "Test User");
        UUID orgId = UuidV7.generate();
        jdbc.update("INSERT INTO organizations (id, name, slug, is_personal, owner_id) VALUES (?, ?, ?, ?, ?)",
                orgId, "Org " + suffix, "org-" + suffix, true, userId);
        UUID leadId = UuidV7.generate();
        jdbc.update("INSERT INTO leads (id, name, email, dedupe_hash) VALUES (?, ?, ?, ?)",
                leadId, "Test Biz", "owner@testbiz.dev", UUID.randomUUID().toString());
        UUID orgLeadId = UuidV7.generate();
        jdbc.update("INSERT INTO org_leads (id, organization_id, lead_id, stage) VALUES (?, ?, ?, ?)",
                orgLeadId, orgId, leadId, "NEW");
        if (withAnalysis) {
            jdbc.update("""
                    INSERT INTO lead_analyses
                      (id, organization_id, org_lead_id, lead_id, health_score, website_score, seo_score,
                       mobile_score, social_score, opportunity_score, summary)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, UuidV7.generate(), orgId, orgLeadId, leadId, 35, 40, 30, 20, 10, 85, "Weak presence.");
        }
        return new Seed(userId, orgId, orgLeadId);
    }
}
