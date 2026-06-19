package com.veloraa.acquisition.internal;

import com.veloraa.acquisition.api.AcquisitionFacade;
import com.veloraa.acquisition.api.OutreachChannel;
import com.veloraa.acquisition.api.OutreachStatus;
import com.veloraa.acquisition.api.OutreachView;
import com.veloraa.ai.api.GeminiClient;
import com.veloraa.inbox.api.GmailFacade;
import com.veloraa.inbox.api.SuppressionFacade;
import com.veloraa.credit.api.CreditFacade;
import com.veloraa.credit.api.CreditSource;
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
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

/** Outreach generation: credit-gated, grounded in an analysis, with a stubbed Gemini. */
@SpringBootTest
@ActiveProfiles("local")
class AcquisitionTest {

    private static final String VALID_JSON = """
            {"subject":"A few notes on your website",
             "body":"I reviewed your site and noticed it isn't mobile-friendly and lacks structured data, which limits how you show up in search. I build lightweight fixes for exactly this. Would a short call next week be useful?"}
            """;

    @Autowired
    private AcquisitionFacade acquisition;
    @Autowired
    private CreditFacade credit;
    @Autowired
    private OutreachMessageRepository messages;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private SuppressionFacade suppression;

    @MockitoBean
    private GeminiClient gemini;

    @MockitoBean
    private GmailFacade gmail;

    @BeforeEach
    void reset() {
        jdbc.execute("TRUNCATE TABLE users CASCADE");
        jdbc.execute("TRUNCATE TABLE leads CASCADE");
        jdbc.execute("TRUNCATE TABLE global_suppressions"); // FK-less; not cleared by the cascades above
        when(gemini.model()).thenReturn("gemini-test");
        when(gemini.generateJson(anyString())).thenReturn(VALID_JSON);
        when(gmail.sendAs(any(), anyString(), anyString(), anyString()))
                .thenReturn(new GmailFacade.SendResult("provider-msg-1", "thread-1"));
    }

    @Test
    void generateChargesOneCreditAndPersists() {
        Seed seed = seed(true);
        credit.grant(seed.orgId, 5, CreditSource.PURCHASE, null, far(), null);

        OutreachView view = acquisition.generate(seed.orgId, seed.orgLeadId, OutreachChannel.EMAIL, seed.userId);

        assertThat(view.channel()).isEqualTo(OutreachChannel.EMAIL);
        assertThat(view.body()).isNotBlank();
        assertThat(view.edited()).isFalse();
        assertThat(credit.balance(seed.orgId)).isEqualTo(4);
        assertThat(messages.countByOrgLeadId(seed.orgLeadId)).isEqualTo(1);
    }

    @Test
    void generateWorksWithoutAnAnalysis() {
        // The best prospects (no website) can't be audited — outreach must still work, pitching
        // from the no-website / cold-open angle. It should produce a draft and charge normally.
        Seed seed = seed(false); // no analysis (the seeded lead also has no website)
        credit.grant(seed.orgId, 5, CreditSource.PURCHASE, null, far(), null);

        OutreachView view = acquisition.generate(seed.orgId, seed.orgLeadId, OutreachChannel.EMAIL, seed.userId);

        assertThat(view.body()).isNotBlank();
        assertThat(credit.balance(seed.orgId)).isEqualTo(4); // charged 1
        assertThat(messages.countByOrgLeadId(seed.orgLeadId)).isEqualTo(1);
    }

    @Test
    void generateRefundsCreditWhenGeminiFails() {
        Seed seed = seed(true);
        credit.grant(seed.orgId, 5, CreditSource.PURCHASE, null, far(), null);
        when(gemini.generateJson(anyString())).thenThrow(AppException.upstream("Gemini down"));

        assertThatThrownBy(() -> acquisition.generate(seed.orgId, seed.orgLeadId, OutreachChannel.LINKEDIN, seed.userId))
                .isInstanceOf(AppException.class);
        assertThat(credit.balance(seed.orgId)).isEqualTo(5); // refunded
        assertThat(messages.countByOrgLeadId(seed.orgLeadId)).isZero();
    }

    @Test
    void updateMarksDraftEdited() {
        Seed seed = seed(true);
        credit.grant(seed.orgId, 5, CreditSource.PURCHASE, null, far(), null);
        OutreachView generated = acquisition.generate(seed.orgId, seed.orgLeadId, OutreachChannel.EMAIL, seed.userId);

        OutreachView updated = acquisition.update(seed.orgId, generated.id(), "Edited subject", "Edited body");

        assertThat(updated.edited()).isTrue();
        assertThat(updated.body()).isEqualTo("Edited body");
        assertThat(updated.subject()).isEqualTo("Edited subject");
    }

    @Test
    void sendMarksDraftAsSent() {
        Seed seed = seed(true);
        credit.grant(seed.orgId, 5, CreditSource.PURCHASE, null, far(), null);
        OutreachView draft = acquisition.generate(seed.orgId, seed.orgLeadId, OutreachChannel.EMAIL, seed.userId);

        OutreachView sent = acquisition.send(seed.orgId, seed.orgLeadId, draft.id(), seed.userId);

        assertThat(sent.status()).isEqualTo(OutreachStatus.SENT);
        assertThat(sent.sentAt()).isNotNull();
    }

    @Test
    void suppressedRecipientIsRejected() {
        Seed seed = seed(true);
        credit.grant(seed.orgId, 5, CreditSource.PURCHASE, null, far(), null);
        OutreachView draft = acquisition.generate(seed.orgId, seed.orgLeadId, OutreachChannel.EMAIL, seed.userId);
        suppression.suppress(seed.orgId, "owner@testbiz.dev", "manual");

        assertThatThrownBy(() -> acquisition.send(seed.orgId, seed.orgLeadId, draft.id(), seed.userId))
                .isInstanceOfSatisfying(AppException.class,
                        e -> assertThat(e.code()).isEqualTo(ErrorCode.CONFLICT));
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
