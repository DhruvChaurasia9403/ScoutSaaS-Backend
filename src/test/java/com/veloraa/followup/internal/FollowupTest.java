package com.veloraa.followup.internal;

import com.veloraa.crm.api.CrmFacade;
import com.veloraa.discovery.api.LeadStage;
import com.veloraa.followup.api.FollowupFacade;
import com.veloraa.followup.api.FollowupStatus;
import com.veloraa.followup.api.SequenceView;
import com.veloraa.followup.api.StepStatus;
import com.veloraa.inbox.api.GmailFacade;
import com.veloraa.inbox.api.SuppressionFacade;
import com.veloraa.shared.id.UuidV7;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Follow-up sequences: start, due-send, cancel, stage-change cancel, suppression skip. */
@SpringBootTest
@ActiveProfiles("local")
class FollowupTest {

    @Autowired
    private FollowupFacade followups;
    @Autowired
    private FollowupService followupService; // package-private bean, for runDueSteps()
    @Autowired
    private SuppressionFacade suppression;
    @Autowired
    private CrmFacade crm;
    @Autowired
    private JdbcTemplate jdbc;

    @MockitoBean
    private GmailFacade gmail;

    @BeforeEach
    void reset() {
        jdbc.execute("TRUNCATE TABLE users CASCADE");
        jdbc.execute("TRUNCATE TABLE leads CASCADE");
        jdbc.execute("TRUNCATE TABLE global_suppressions"); // FK-less; not cleared by the cascades above
        when(gmail.sendAs(any(), anyString(), anyString(), anyString()))
                .thenReturn(new com.veloraa.inbox.api.GmailFacade.SendResult("gmail-msg-1", "thread-1"));
    }

    @Test
    void startCreatesThreePendingSteps() {
        Seed seed = seed();
        SequenceView sequence = followups.startSequence(seed.orgId, seed.orgLeadId, seed.userId);

        assertThat(sequence.status()).isEqualTo(FollowupStatus.ACTIVE);
        assertThat(sequence.steps()).hasSize(3);
        assertThat(sequence.steps()).allMatch(s -> s.status() == StepStatus.PENDING);
    }

    @Test
    void dueStepIsSentViaGmail() {
        Seed seed = seed();
        SequenceView sequence = followups.startSequence(seed.orgId, seed.orgLeadId, seed.userId);
        makeStepDue(sequence.id(), 0);

        followupService.runDueSteps();

        SequenceView after = followups.getSequence(seed.orgId, seed.orgLeadId).orElseThrow();
        assertThat(after.steps().get(0).status()).isEqualTo(StepStatus.SENT);
        assertThat(after.steps().get(1).status()).isEqualTo(StepStatus.PENDING);
        verify(gmail).sendAs(eq(seed.userId), eq("owner@testbiz.dev"), anyString(), anyString());
    }

    @Test
    void cancelForLeadCancelsPendingSteps() {
        Seed seed = seed();
        followups.startSequence(seed.orgId, seed.orgLeadId, seed.userId);

        followups.cancelForLead(seed.orgId, seed.orgLeadId, "manual");

        SequenceView after = followups.getSequence(seed.orgId, seed.orgLeadId).orElseThrow();
        assertThat(after.status()).isEqualTo(FollowupStatus.CANCELLED);
        assertThat(after.steps()).allMatch(s -> s.status() == StepStatus.CANCELLED);
    }

    @Test
    void movingLeadToLostCancelsTheSequence() {
        Seed seed = seed();
        followups.startSequence(seed.orgId, seed.orgLeadId, seed.userId);

        crm.changeStage(seed.orgId, seed.orgLeadId, LeadStage.LOST, seed.userId);

        SequenceView after = followups.getSequence(seed.orgId, seed.orgLeadId).orElseThrow();
        assertThat(after.status()).isEqualTo(FollowupStatus.CANCELLED);
    }

    @Test
    void suppressedRecipientStepIsSkipped() {
        Seed seed = seed();
        SequenceView sequence = followups.startSequence(seed.orgId, seed.orgLeadId, seed.userId);
        suppression.suppress(seed.orgId, "owner@testbiz.dev", "manual");
        makeStepDue(sequence.id(), 0);

        followupService.runDueSteps();

        SequenceView after = followups.getSequence(seed.orgId, seed.orgLeadId).orElseThrow();
        assertThat(after.steps().get(0).status()).isEqualTo(StepStatus.SKIPPED);
        verify(gmail, never()).sendAs(any(), anyString(), anyString(), anyString());
    }

    private void makeStepDue(UUID sequenceId, int stepOrder) {
        jdbc.update("UPDATE followup_steps SET run_at = now() - interval '1 hour' "
                + "WHERE sequence_id = ? AND step_order = ?", sequenceId, stepOrder);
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
        jdbc.update("INSERT INTO leads (id, name, email, dedupe_hash) VALUES (?, ?, ?, ?)",
                leadId, "Test Biz", "owner@testbiz.dev", UUID.randomUUID().toString());
        UUID orgLeadId = UuidV7.generate();
        jdbc.update("INSERT INTO org_leads (id, organization_id, lead_id, stage) VALUES (?, ?, ?, ?)",
                orgLeadId, orgId, leadId, "NEW");
        return new Seed(userId, orgId, orgLeadId);
    }
}
