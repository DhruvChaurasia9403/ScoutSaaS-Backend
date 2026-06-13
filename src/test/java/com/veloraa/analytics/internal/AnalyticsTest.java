package com.veloraa.analytics.internal;

import com.veloraa.analytics.api.AnalyticsFacade;
import com.veloraa.analytics.api.DashboardView;
import com.veloraa.shared.id.UuidV7;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Analytics composes the funnel + pipeline + proposal rollup from a seeded scenario. */
@SpringBootTest
@ActiveProfiles("local")
class AnalyticsTest {

    @Autowired
    private AnalyticsFacade analytics;
    @Autowired
    private JdbcTemplate jdbc;

    private UUID orgId;

    @BeforeEach
    void reset() {
        jdbc.execute("TRUNCATE TABLE users CASCADE");
        jdbc.execute("TRUNCATE TABLE leads CASCADE");
        UUID userId = UuidV7.generate();
        String suffix = UUID.randomUUID().toString().substring(0, 12);
        jdbc.update("INSERT INTO users (id, google_sub, email, name) VALUES (?, ?, ?, ?)",
                userId, "sub-" + suffix, suffix + "@test.dev", "Test User");
        orgId = UuidV7.generate();
        jdbc.update("INSERT INTO organizations (id, name, slug, is_personal, owner_id) VALUES (?, ?, ?, ?, ?)",
                orgId, "Org " + suffix, "org-" + suffix, true, userId);
    }

    @Test
    void dashboardComposesFunnelPipelineAndProposals() {
        SL a = seedLead("Alpha", "NEW");
        SL b = seedLead("Bravo", "CONTACTED");
        seedLead("Charlie", "WON");

        analyze(a);
        analyze(b);              // 2 distinct leads analyzed
        outreach(a, "SENT");
        outreach(b, "REPLIED");  // contacted=2, replied=1
        proposal(a, "SENT");
        proposal(b, "ACCEPTED"); // proposals total=2, sent=2, accepted=1

        DashboardView d = analytics.dashboard(orgId);

        assertThat(d.funnel().discovered()).isEqualTo(3);
        assertThat(d.funnel().analyzed()).isEqualTo(2);
        assertThat(d.funnel().contacted()).isEqualTo(2);
        assertThat(d.funnel().replied()).isEqualTo(1);
        assertThat(d.funnel().won()).isEqualTo(1);

        assertThat(d.pipelineByStage().get("NEW")).isEqualTo(1);
        assertThat(d.pipelineByStage().get("CONTACTED")).isEqualTo(1);
        assertThat(d.pipelineByStage().get("WON")).isEqualTo(1);
        assertThat(d.pipelineByStage().get("QUALIFIED")).isZero();
        assertThat(d.pipelineByStage().get("LOST")).isZero();

        assertThat(d.proposals().total()).isEqualTo(2);
        assertThat(d.proposals().sent()).isEqualTo(2);
        assertThat(d.proposals().accepted()).isEqualTo(1);

        assertThat(d.creditBalance()).isZero();
    }

    @Test
    void emptyOrgReportsZeros() {
        DashboardView d = analytics.dashboard(orgId);
        assertThat(d.funnel().discovered()).isZero();
        assertThat(d.funnel().analyzed()).isZero();
        assertThat(d.pipelineByStage().get("NEW")).isZero();
        assertThat(d.proposals().total()).isZero();
    }

    private record SL(UUID orgLeadId, UUID leadId) {
    }

    private SL seedLead(String name, String stage) {
        UUID leadId = UuidV7.generate();
        jdbc.update("INSERT INTO leads (id, name, email, dedupe_hash) VALUES (?, ?, ?, ?)",
                leadId, name, name.toLowerCase() + "@biz.dev", UUID.randomUUID().toString());
        UUID orgLeadId = UuidV7.generate();
        jdbc.update("INSERT INTO org_leads (id, organization_id, lead_id, stage) VALUES (?, ?, ?, ?)",
                orgLeadId, orgId, leadId, stage);
        return new SL(orgLeadId, leadId);
    }

    private void analyze(SL sl) {
        jdbc.update("""
                INSERT INTO lead_analyses
                  (id, organization_id, org_lead_id, lead_id, health_score, website_score, seo_score,
                   mobile_score, social_score, opportunity_score, summary)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, UuidV7.generate(), orgId, sl.orgLeadId, sl.leadId, 30, 30, 30, 30, 30, 70, "x");
    }

    private void outreach(SL sl, String status) {
        jdbc.update("""
                INSERT INTO outreach_messages
                  (id, organization_id, org_lead_id, lead_id, channel, body, edited, status, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, now(), now())
                """, UuidV7.generate(), orgId, sl.orgLeadId, sl.leadId, "EMAIL", "body", false, status);
    }

    private void proposal(SL sl, String status) {
        jdbc.update("""
                INSERT INTO proposals
                  (id, organization_id, org_lead_id, lead_id, title, content, status, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, now(), now())
                """, UuidV7.generate(), orgId, sl.orgLeadId, sl.leadId, "Proposal", "{}", status);
    }
}
