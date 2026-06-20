package com.veloraa.team.internal;

import com.veloraa.shared.error.AppException;
import com.veloraa.shared.error.ErrorCode;
import com.veloraa.shared.id.UuidV7;
import com.veloraa.mail.api.NotificationFacade;
import com.veloraa.team.api.TeamFacade;
import com.veloraa.team.api.TeamView;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;

/** Team invites + seat enforcement + accept flow (Pro = 2 seats), against embedded Postgres. */
@SpringBootTest
@ActiveProfiles("local")
class TeamTest {

    @Autowired
    private TeamFacade team;
    @Autowired
    private JdbcTemplate jdbc;

    @MockitoBean
    private NotificationFacade notifications;

    @BeforeEach
    void reset() {
        jdbc.execute("TRUNCATE TABLE users CASCADE"); // cascades orgs, members, subscriptions, invites
    }

    @Test
    void inviteThenAcceptAddsMemberAndIsIdempotentlyClosed() {
        UUID owner = seedUser("owner@test.dev");
        UUID org = seedProOrg(owner); // Pro = 2 seats; owner uses 1

        TeamView afterInvite = team.invite(org, owner, "Teammate@Test.dev", "MEMBER").team();
        assertThat(afterInvite.seatsTotal()).isEqualTo(2);
        assertThat(afterInvite.seatsUsed()).isEqualTo(2); // owner + 1 pending invite
        assertThat(afterInvite.invites()).singleElement()
                .satisfies(i -> assertThat(i.email()).isEqualTo("teammate@test.dev")); // normalized

        String rawToken = capturedInviteToken();

        // The invitee signs in with the invited email and accepts.
        UUID teammate = seedUser("teammate@test.dev");
        var accepted = team.accept(rawToken, teammate, "teammate@test.dev");
        assertThat(accepted.organizationId()).isEqualTo(org);

        TeamView afterAccept = team.view(org);
        assertThat(afterAccept.members()).hasSize(2);
        assertThat(afterAccept.invites()).isEmpty();

        // The token is single-use — a second accept is rejected.
        assertThatThrownBy(() -> team.accept(rawToken, teammate, "teammate@test.dev"))
                .isInstanceOf(AppException.class);
    }

    @Test
    void seatCapBlocksInvitesBeyondThePlan() {
        UUID owner = seedUser("owner@test.dev");
        UUID org = seedProOrg(owner); // 2 seats

        team.invite(org, owner, "first@test.dev", "MEMBER"); // owner + 1 invite = 2/2
        assertThatThrownBy(() -> team.invite(org, owner, "second@test.dev", "MEMBER"))
                .isInstanceOfSatisfying(AppException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.CONFLICT));
    }

    @Test
    void acceptRejectsAMismatchedEmail() {
        UUID owner = seedUser("owner@test.dev");
        UUID org = seedProOrg(owner);
        team.invite(org, owner, "invited@test.dev", "MEMBER");
        String rawToken = capturedInviteToken();

        UUID other = seedUser("someone-else@test.dev");
        assertThatThrownBy(() -> team.accept(rawToken, other, "someone-else@test.dev"))
                .isInstanceOfSatisfying(AppException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.FORBIDDEN));
    }

    @Test
    void renameRoleChangeAndLeave() {
        UUID owner = seedUser("owner@test.dev");
        UUID org = seedProOrg(owner);
        UUID member = seedUser("member@test.dev");
        // Bring a member in via invite + accept.
        team.invite(org, owner, "member@test.dev", "MEMBER");
        team.accept(capturedInviteToken(), member, "member@test.dev");

        // Rename the workspace.
        TeamView renamed = team.renameWorkspace(org, owner, "Acme Studio");
        assertThat(renamed.members()).hasSize(2);

        // Owner promotes the member to ADMIN.
        TeamView promoted = team.changeRole(org, owner, member, "ADMIN");
        assertThat(promoted.members())
                .filteredOn(m -> m.userId().equals(member)).singleElement()
                .satisfies(m -> assertThat(m.role()).isEqualTo("ADMIN"));

        // The member leaves the org themselves.
        team.leave(org, member);
        assertThat(team.view(org).members()).hasSize(1);

        // The owner cannot leave their own org.
        assertThatThrownBy(() -> team.leave(org, owner)).isInstanceOf(AppException.class);
    }

    // ---- helpers ----

    private String capturedInviteToken() {
        ArgumentCaptor<String> token = ArgumentCaptor.forClass(String.class);
        verify(notifications).sendTeamInvite(any(), any(), any(), token.capture());
        return token.getValue();
    }

    private UUID seedUser(String email) {
        UUID userId = UuidV7.generate();
        String suffix = UUID.randomUUID().toString().substring(0, 12);
        jdbc.update("INSERT INTO users (id, google_sub, email, name) VALUES (?, ?, ?, ?)",
                userId, "sub-" + suffix, email, "User");
        return userId;
    }

    /** Org owned by {@code owner}, on the Pro plan (2 seats). */
    private UUID seedProOrg(UUID owner) {
        UUID orgId = UuidV7.generate();
        String suffix = UUID.randomUUID().toString().substring(0, 12);
        jdbc.update("INSERT INTO organizations (id, name, slug, is_personal, owner_id) VALUES (?, ?, ?, ?, ?)",
                orgId, "Org " + suffix, "org-" + suffix, false, owner);
        jdbc.update("INSERT INTO organization_members (organization_id, user_id, org_role, created_at) "
                + "VALUES (?, ?, ?, now())", orgId, owner, "OWNER");
        jdbc.update("INSERT INTO subscriptions (id, organization_id, plan_code, current_period_end) "
                + "VALUES (?, ?, ?, ?)", UuidV7.generate(), orgId, "PRO",
                Timestamp.from(Instant.now().plus(30, ChronoUnit.DAYS)));
        return orgId;
    }
}
