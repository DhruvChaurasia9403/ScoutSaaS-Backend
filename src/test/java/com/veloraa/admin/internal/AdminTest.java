package com.veloraa.admin.internal;

import com.veloraa.admin.api.AdminFacade;
import com.veloraa.admin.api.AdminOrgDetailView;
import com.veloraa.admin.api.AdminOrgRow;
import com.veloraa.admin.api.PlatformStatsView;
import com.veloraa.credit.api.CreditFacade;
import com.veloraa.credit.api.CreditSource;
import com.veloraa.shared.id.UuidV7;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Admin console: platform stats, org listing with owner email + balance, org detail, credit adjustment. */
@SpringBootTest
@ActiveProfiles("local")
class AdminTest {

    @Autowired
    private AdminFacade admin;
    @Autowired
    private CreditFacade credit;
    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void reset() {
        jdbc.execute("TRUNCATE TABLE users CASCADE");
        jdbc.execute("TRUNCATE TABLE leads CASCADE");
    }

    @Test
    void platformStatsCountsOrgsAndUsers() {
        UUID owner = seedUser("owner1@test.dev");
        seedOrg("Acme", owner);
        UUID other = seedUser("two@test.dev");
        seedOrg("Bravo", other);

        PlatformStatsView stats = admin.platformStats();

        assertThat(stats.organizations()).isEqualTo(2);
        assertThat(stats.users()).isEqualTo(2);
    }

    @Test
    void listOrgsShowsOwnerEmailMembersAndBalance() {
        UUID owner = seedUser("owner1@test.dev");
        UUID member = seedUser("member@test.dev");
        UUID org = seedOrg("Acme", owner);
        addMember(org, owner, "OWNER");
        addMember(org, member, "MEMBER");
        credit.grant(org, 50, CreditSource.PURCHASE, null, far(), null);

        AdminOrgRow row = admin.listOrgs(null).stream()
                .filter(r -> r.id().equals(org)).findFirst().orElseThrow();

        assertThat(row.ownerEmail()).isEqualTo("owner1@test.dev");
        assertThat(row.memberCount()).isEqualTo(2);
        assertThat(row.creditBalance()).isEqualTo(50);
        assertThat(row.personal()).isTrue();
        assertThat(row.planCode()).isEqualTo("FREE");
    }

    @Test
    void listOrgsFiltersByNameOrOwnerEmail() {
        UUID alice = seedUser("alice@acme.dev");
        UUID bob = seedUser("bob@globex.dev");
        UUID acme = seedOrg("Acme Inc", alice);
        UUID globex = seedOrg("Globex", bob);
        addMember(acme, alice, "OWNER");
        addMember(globex, bob, "OWNER");

        // Match by org name.
        assertThat(admin.listOrgs("acme")).extracting(AdminOrgRow::id).contains(acme).doesNotContain(globex);
        // Match by owner email.
        assertThat(admin.listOrgs("globex.dev")).extracting(AdminOrgRow::id).contains(globex).doesNotContain(acme);
        // Blank query returns both.
        assertThat(admin.listOrgs(null)).extracting(AdminOrgRow::id).contains(acme, globex);
    }

    @Test
    void orgDetailReturnsMembersBalanceAndDashboard() {
        UUID owner = seedUser("owner1@test.dev");
        UUID member = seedUser("member@test.dev");
        UUID org = seedOrg("Acme", owner);
        addMember(org, owner, "OWNER");
        addMember(org, member, "MEMBER");
        seedOrgLead(org); // one lead -> dashboard discovered = 1
        credit.grant(org, 40, CreditSource.PURCHASE, null, far(), null);

        AdminOrgDetailView detail = admin.orgDetail(org);

        assertThat(detail.ownerEmail()).isEqualTo("owner1@test.dev");
        assertThat(detail.members()).hasSize(2);
        assertThat(detail.creditBalance()).isEqualTo(40);
        assertThat(detail.dashboard().funnel().discovered()).isEqualTo(1);
    }

    @Test
    void adjustCreditsChangesTheBalance() {
        UUID owner = seedUser("owner1@test.dev");
        UUID org = seedOrg("Acme", owner);
        addMember(org, owner, "OWNER");

        AdminOrgDetailView after = adjustAndReturn(org, owner);

        assertThat(after.creditBalance()).isEqualTo(30);
        assertThat(credit.balance(org)).isEqualTo(30);
    }

    private AdminOrgDetailView adjustAndReturn(UUID org, UUID actor) {
        admin.adjustCredits(org, 30, "manual comp", actor);
        return admin.orgDetail(org);
    }

    private static Instant far() {
        return Instant.now().plus(365, ChronoUnit.DAYS);
    }

    private UUID seedUser(String email) {
        UUID userId = UuidV7.generate();
        String suffix = UUID.randomUUID().toString().substring(0, 12);
        jdbc.update("INSERT INTO users (id, google_sub, email, name) VALUES (?, ?, ?, ?)",
                userId, "sub-" + suffix, email, "Test User");
        return userId;
    }

    private UUID seedOrg(String name, UUID ownerId) {
        UUID orgId = UuidV7.generate();
        String suffix = UUID.randomUUID().toString().substring(0, 12);
        jdbc.update("INSERT INTO organizations (id, name, slug, is_personal, owner_id) VALUES (?, ?, ?, ?, ?)",
                orgId, name, "org-" + suffix, true, ownerId);
        return orgId;
    }

    private void addMember(UUID orgId, UUID userId, String role) {
        jdbc.update("INSERT INTO organization_members (organization_id, user_id, org_role, created_at) "
                + "VALUES (?, ?, ?, now())", orgId, userId, role);
    }

    private void seedOrgLead(UUID orgId) {
        UUID leadId = UuidV7.generate();
        jdbc.update("INSERT INTO leads (id, name, email, dedupe_hash) VALUES (?, ?, ?, ?)",
                leadId, "Biz", "biz@test.dev", UUID.randomUUID().toString());
        jdbc.update("INSERT INTO org_leads (id, organization_id, lead_id, stage) VALUES (?, ?, ?, ?)",
                UuidV7.generate(), orgId, leadId, "NEW");
    }
}
