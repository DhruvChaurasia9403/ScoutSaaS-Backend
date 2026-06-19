package com.veloraa.acquisition.internal;

import com.veloraa.acquisition.api.OutreachChannel;
import com.veloraa.acquisition.api.OutreachStatus;
import com.veloraa.crm.api.CrmActivityType;
import com.veloraa.crm.api.CrmFacade;
import com.veloraa.followup.api.FollowupFacade;
import com.veloraa.followup.api.FollowupStatus;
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

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * Reply-sync orchestration with a stubbed Gmail: a detected reply marks the
 * outreach REPLIED, cancels the follow-up sequence, and lands on the CRM timeline;
 * a reply that predates our send (or an unattributable message) is left alone.
 */
@SpringBootTest
@ActiveProfiles("local")
class ReplySyncTest {

    @Autowired
    private ReplySyncService replySync;
    @Autowired
    private OutreachMessageRepository messages;
    @Autowired
    private FollowupFacade followups;
    @Autowired
    private CrmFacade crm;
    @Autowired
    private SuppressionFacade suppression;
    @Autowired
    private JdbcTemplate jdbc;

    @MockitoBean
    private GmailFacade gmail;

    @BeforeEach
    void reset() {
        jdbc.execute("TRUNCATE TABLE users CASCADE");
        jdbc.execute("TRUNCATE TABLE leads CASCADE");
        jdbc.execute("TRUNCATE TABLE global_suppressions"); // FK-less; not cleared by the cascades above
    }

    @Test
    void detectedReplyMarksRepliedCancelsFollowupAndLogs() {
        Seed seed = seed();
        OutreachMessage message = sentOutreach(seed, "thread-1");
        followups.startSequence(seed.orgId, seed.orgLeadId, seed.userId); // ACTIVE
        Instant replyTime = Instant.now().plusSeconds(120);
        when(gmail.fetchThreadReplies(any(), any())).thenReturn(List.of(
                new GmailFacade.ReplyInfo("thread-1", "owner@testbiz.dev", replyTime, "Sounds good, let's talk")));

        replySync.syncReplies();

        OutreachMessage after = messages.findById(message.getId()).orElseThrow();
        assertThat(after.getStatus()).isEqualTo(OutreachStatus.REPLIED);
        assertThat(after.getRepliedAt()).isNotNull();
        assertThat(followups.getSequence(seed.orgId, seed.orgLeadId).orElseThrow().status())
                .isEqualTo(FollowupStatus.CANCELLED);
        assertThat(crm.timeline(seed.orgId, seed.orgLeadId))
                .anyMatch(a -> a.type() == CrmActivityType.REPLY_RECEIVED);
    }

    @Test
    void replyTimestampedBeforeOurSendIsIgnored() {
        Seed seed = seed();
        OutreachMessage message = sentOutreach(seed, "thread-2");
        followups.startSequence(seed.orgId, seed.orgLeadId, seed.userId);
        Instant beforeSend = Instant.now().minusSeconds(3600);
        when(gmail.fetchThreadReplies(any(), any())).thenReturn(List.of(
                new GmailFacade.ReplyInfo("thread-2", "someone@else.com", beforeSend, "earlier message")));

        replySync.syncReplies();

        assertThat(messages.findById(message.getId()).orElseThrow().getStatus()).isEqualTo(OutreachStatus.SENT);
        assertThat(followups.getSequence(seed.orgId, seed.orgLeadId).orElseThrow().status())
                .isEqualTo(FollowupStatus.ACTIVE);
    }

    @Test
    void messagesWithoutAKnownSenderAreSkipped() {
        Seed seed = seed();
        OutreachMessage message = sentOutreach(seed, "thread-3");
        // Legacy (8a) sends have no sent_by_user_id, so we can't re-open the thread as anyone.
        jdbc.update("UPDATE outreach_messages SET sent_by_user_id = NULL WHERE id = ?", message.getId());
        when(gmail.fetchThreadReplies(any(), any())).thenReturn(List.of(
                new GmailFacade.ReplyInfo("thread-3", "x@y.com", Instant.now().plusSeconds(60), "hi")));

        replySync.syncReplies();

        assertThat(messages.findById(message.getId()).orElseThrow().getStatus()).isEqualTo(OutreachStatus.SENT);
    }

    @Test
    void replyAskingToUnsubscribeSuppressesTheSenderGlobally() {
        Seed seed = seed();
        OutreachMessage message = sentOutreach(seed, "thread-optout");
        when(gmail.fetchThreadReplies(any(), any())).thenReturn(List.of(
                new GmailFacade.ReplyInfo("thread-optout", "owner@testbiz.dev",
                        Instant.now().plusSeconds(90), "Please unsubscribe me, not interested.")));

        replySync.syncReplies();

        assertThat(suppression.isGloballySuppressed("owner@testbiz.dev")).isTrue();
        assertThat(messages.findById(message.getId()).orElseThrow().getStatus())
                .isEqualTo(OutreachStatus.REPLIED);
    }

    @Test
    void bounceIsNotTreatedAsAReplyAndKillsTheDeadAddress() {
        Seed seed = seed();
        OutreachMessage message = sentOutreach(seed, "thread-bounce");
        followups.startSequence(seed.orgId, seed.orgLeadId, seed.userId);
        when(gmail.fetchThreadReplies(any(), any())).thenReturn(List.of(
                new GmailFacade.ReplyInfo("thread-bounce", "mailer-daemon@googlemail.com",
                        Instant.now().plusSeconds(30),
                        "Address not found. Your message wasn't delivered to owner@testbiz.dev because the domain couldn't be found.")));

        replySync.syncReplies();

        OutreachMessage after = messages.findById(message.getId()).orElseThrow();
        // A bounce is NOT a reply: status BOUNCED, never REPLIED, and the pipeline must NOT advance.
        assertThat(after.getStatus()).isEqualTo(OutreachStatus.BOUNCED);
        assertThat(after.getReplySnippet()).contains("Address not found");
        assertThat(crm.timeline(seed.orgId, seed.orgLeadId))
                .anyMatch(a -> a.type() == CrmActivityType.BOUNCED)
                .noneMatch(a -> a.type() == CrmActivityType.REPLY_RECEIVED);
        // The dead address is suppressed for the org and cleared from the shared lead pool.
        assertThat(suppression.isSuppressed(seed.orgId, "owner@testbiz.dev")).isTrue();
        String leadEmail = jdbc.queryForObject("SELECT email FROM leads WHERE id = ?", String.class, seed.leadId);
        assertThat(leadEmail).isNull();
        // And the follow-up sequence is stopped (no point nudging a dead mailbox).
        assertThat(followups.getSequence(seed.orgId, seed.orgLeadId).orElseThrow().status())
                .isEqualTo(FollowupStatus.CANCELLED);
    }

    private OutreachMessage sentOutreach(Seed seed, String threadId) {
        OutreachMessage message = new OutreachMessage(seed.orgId, seed.orgLeadId, seed.leadId,
                OutreachChannel.EMAIL, "Subject", "Body", "gemini-test");
        message.markSent("provider-msg", threadId, "owner@testbiz.dev", seed.userId);
        return messages.save(message);
    }

    private record Seed(UUID userId, UUID orgId, UUID orgLeadId, UUID leadId) {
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
        return new Seed(userId, orgId, orgLeadId, leadId);
    }
}
