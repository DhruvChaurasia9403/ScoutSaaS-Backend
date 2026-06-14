package com.veloraa.acquisition.internal;

import com.veloraa.acquisition.api.AcquisitionFacade;
import com.veloraa.acquisition.api.InboxThreadView;
import com.veloraa.acquisition.api.OutreachStatus;
import com.veloraa.shared.id.UuidV7;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** The dynamic outbound inbox: one thread per contacted lead, with the thread's roll-up status. */
@SpringBootTest
@ActiveProfiles("local")
class InboxTest {

    @Autowired
    private AcquisitionFacade acquisition;
    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void reset() {
        jdbc.execute("TRUNCATE TABLE users CASCADE");
        jdbc.execute("TRUNCATE TABLE leads CASCADE");
    }

    @Test
    void inboxGroupsMessagesByLeadWithRollupStatus() {
        UUID userId = UuidV7.generate();
        String suffix = UUID.randomUUID().toString().substring(0, 12);
        jdbc.update("INSERT INTO users (id, google_sub, email, name) VALUES (?, ?, ?, ?)",
                userId, "sub-" + suffix, suffix + "@test.dev", "Test User");
        UUID orgId = UuidV7.generate();
        jdbc.update("INSERT INTO organizations (id, name, slug, is_personal, owner_id) VALUES (?, ?, ?, ?, ?)",
                orgId, "Org " + suffix, "org-" + suffix, true, userId);

        UUID leadA = seedLead("Alpha Cafe", "a@alpha.dev");
        UUID orgLeadA = seedOrgLead(orgId, leadA);
        UUID leadB = seedLead("Beta Bakery", "b@beta.dev");
        UUID orgLeadB = seedOrgLead(orgId, leadB);

        // Lead A: a draft + a sent message  -> thread status SENT (2 messages).
        seedMessage(orgId, orgLeadA, leadA, OutreachStatus.DRAFT, null, null, Instant.now().minusSeconds(120));
        seedMessage(orgId, orgLeadA, leadA, OutreachStatus.SENT, Instant.now().minusSeconds(60), null,
                Instant.now().minusSeconds(60));
        // Lead B: one replied message -> thread status REPLIED, most recent activity.
        seedMessage(orgId, orgLeadB, leadB, OutreachStatus.REPLIED, Instant.now().minusSeconds(30),
                Instant.now().minusSeconds(10), Instant.now().minusSeconds(10));

        List<InboxThreadView> inbox = acquisition.listInbox(orgId);

        assertThat(inbox).hasSize(2);
        InboxThreadView threadA = inbox.stream().filter(t -> t.orgLeadId().equals(orgLeadA)).findFirst().orElseThrow();
        InboxThreadView threadB = inbox.stream().filter(t -> t.orgLeadId().equals(orgLeadB)).findFirst().orElseThrow();

        assertThat(threadA.company()).isEqualTo("Alpha Cafe");
        assertThat(threadA.status()).isEqualTo(OutreachStatus.SENT);
        assertThat(threadA.messageCount()).isEqualTo(2);
        assertThat(threadA.contactEmail()).isEqualTo("a@alpha.dev");

        assertThat(threadB.status()).isEqualTo(OutreachStatus.REPLIED);
        assertThat(threadB.messageCount()).isEqualTo(1);
        assertThat(threadB.repliedAt()).isNotNull();

        // Most-recently-active thread (B replied last) comes first.
        assertThat(inbox.get(0).orgLeadId()).isEqualTo(orgLeadB);
    }

    @Test
    void emptyInboxIsEmptyList() {
        UUID userId = UuidV7.generate();
        String suffix = UUID.randomUUID().toString().substring(0, 12);
        jdbc.update("INSERT INTO users (id, google_sub, email, name) VALUES (?, ?, ?, ?)",
                userId, "sub-" + suffix, suffix + "@test.dev", "Test User");
        UUID orgId = UuidV7.generate();
        jdbc.update("INSERT INTO organizations (id, name, slug, is_personal, owner_id) VALUES (?, ?, ?, ?, ?)",
                orgId, "Org " + suffix, "org-" + suffix, true, userId);

        assertThat(acquisition.listInbox(orgId)).isEmpty();
    }

    private UUID seedLead(String name, String email) {
        UUID leadId = UuidV7.generate();
        jdbc.update("INSERT INTO leads (id, name, email, dedupe_hash) VALUES (?, ?, ?, ?)",
                leadId, name, email, UUID.randomUUID().toString());
        return leadId;
    }

    private UUID seedOrgLead(UUID orgId, UUID leadId) {
        UUID orgLeadId = UuidV7.generate();
        jdbc.update("INSERT INTO org_leads (id, organization_id, lead_id, stage) VALUES (?, ?, ?, ?)",
                orgLeadId, orgId, leadId, "NEW");
        return orgLeadId;
    }

    private void seedMessage(UUID orgId, UUID orgLeadId, UUID leadId, OutreachStatus status,
                             Instant sentAt, Instant repliedAt, Instant updatedAt) {
        jdbc.update("""
                INSERT INTO outreach_messages
                  (id, organization_id, org_lead_id, lead_id, channel, body, status, sent_at, replied_at,
                   created_at, updated_at)
                VALUES (?, ?, ?, ?, 'EMAIL', ?, ?, ?, ?, ?, ?)
                """,
                UuidV7.generate(), orgId, orgLeadId, leadId, "Hi there.", status.name(),
                sentAt == null ? null : Timestamp.from(sentAt),
                repliedAt == null ? null : Timestamp.from(repliedAt),
                Timestamp.from(updatedAt), Timestamp.from(updatedAt));
    }
}
