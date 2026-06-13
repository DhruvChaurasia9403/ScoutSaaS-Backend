package com.veloraa.inbox.internal;

import com.veloraa.inbox.api.ContactPolicyFacade;
import com.veloraa.inbox.api.SuppressionFacade;
import com.veloraa.shared.error.AppException;
import com.veloraa.shared.error.ErrorCode;
import com.veloraa.shared.id.UuidV7;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Protecting prospected business owners: a global opt-out stops every org, and the
 * shared lead pool is governed by a cross-org cooldown + distinct-sender cap.
 */
@SpringBootTest
@ActiveProfiles("local")
class ContactGuardTest {

    @Autowired
    private SuppressionFacade suppression;
    @Autowired
    private ContactPolicyFacade contactPolicy;
    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void reset() {
        jdbc.execute("TRUNCATE TABLE users CASCADE");   // cascades orgs -> lead_contacts
        jdbc.execute("TRUNCATE TABLE leads CASCADE");    // cascades lead_contacts
        jdbc.execute("TRUNCATE TABLE global_suppressions");
    }

    @Test
    void globalOptOutStopsEveryOrg() {
        UUID orgA = seedOrg();
        UUID orgB = seedOrg();

        suppression.suppressGlobally("owner@biz.com", "OPT_OUT");

        assertThat(suppression.isGloballySuppressed("OWNER@biz.com")).isTrue(); // normalized
        assertThat(suppression.isSuppressed(orgA, "owner@biz.com")).isTrue();
        assertThat(suppression.isSuppressed(orgB, "owner@biz.com")).isTrue();
        assertThat(suppression.isSuppressed(orgA, "someone-else@biz.com")).isFalse();
    }

    @Test
    void aDifferentOrgIsBlockedWithinTheCooldown() {
        UUID leadId = seedLead();
        UUID orgA = seedOrg();
        UUID orgB = seedOrg();

        contactPolicy.recordContact(leadId, orgA);

        assertThat(contactPolicy.statusFor(leadId, orgB).blocked()).isTrue();   // cooldown
        assertThat(contactPolicy.statusFor(leadId, orgA).blocked()).isFalse();  // same org: own follow-up
        assertThatThrownBy(() -> contactPolicy.assertCanContact(leadId, orgB))
                .isInstanceOfSatisfying(AppException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.CONFLICT));
        assertThatCode(() -> contactPolicy.assertCanContact(leadId, orgA)).doesNotThrowAnyException();
    }

    @Test
    void theCooldownClearsAfterItPasses() {
        UUID leadId = seedLead();
        UUID orgA = seedOrg();
        UUID orgB = seedOrg();
        contactPolicy.recordContact(leadId, orgA);

        agePlatformContacts(leadId); // 30 days ago > 21-day cooldown

        assertThat(contactPolicy.statusFor(leadId, orgB).blocked()).isFalse();
    }

    @Test
    void theDistinctSenderCapBlocksAFourthOrg() {
        UUID leadId = seedLead();
        UUID orgA = seedOrg();
        UUID orgB = seedOrg();
        UUID orgC = seedOrg();
        UUID orgD = seedOrg();
        contactPolicy.recordContact(leadId, orgA);
        contactPolicy.recordContact(leadId, orgB);
        contactPolicy.recordContact(leadId, orgC);
        // Past the cooldown but still inside the 90-day window, so only the cap applies.
        agePlatformContacts(leadId);

        assertThat(contactPolicy.statusFor(leadId, orgD).blocked()).isTrue();   // 3 distinct already
        assertThat(contactPolicy.statusFor(leadId, orgA).blocked()).isFalse();  // already a sender
    }

    private void agePlatformContacts(UUID leadId) {
        jdbc.update("UPDATE lead_contacts SET last_contacted_at = now() - interval '30 days' WHERE lead_id = ?",
                leadId);
    }

    private UUID seedOrg() {
        UUID userId = UuidV7.generate();
        String suffix = UUID.randomUUID().toString().substring(0, 12);
        jdbc.update("INSERT INTO users (id, google_sub, email, name) VALUES (?, ?, ?, ?)",
                userId, "sub-" + suffix, suffix + "@test.dev", "Test User");
        UUID orgId = UuidV7.generate();
        jdbc.update("INSERT INTO organizations (id, name, slug, is_personal, owner_id) VALUES (?, ?, ?, ?, ?)",
                orgId, "Org " + suffix, "org-" + suffix, true, userId);
        return orgId;
    }

    private UUID seedLead() {
        UUID leadId = UuidV7.generate();
        jdbc.update("INSERT INTO leads (id, name, email, dedupe_hash) VALUES (?, ?, ?, ?)",
                leadId, "Test Biz", "owner@biz.com", UUID.randomUUID().toString());
        return leadId;
    }
}
