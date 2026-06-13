package com.veloraa.auth.internal;

import com.veloraa.auth.api.CreatedPat;
import com.veloraa.auth.api.PatFacade;
import com.veloraa.auth.api.PatPrincipal;
import com.veloraa.auth.api.PatView;
import com.veloraa.shared.error.AppException;
import com.veloraa.shared.error.ErrorCode;
import com.veloraa.shared.id.UuidV7;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Personal access tokens: create (raw shown once), authenticate, scope levels, revoke, membership guard. */
@SpringBootTest
@ActiveProfiles("local")
class PatTest {

    @Autowired
    private PatFacade pats;
    @Autowired
    private JdbcTemplate jdbc;

    private UUID userId;
    private UUID orgId;

    @BeforeEach
    void reset() {
        jdbc.execute("TRUNCATE TABLE users CASCADE");
        userId = UuidV7.generate();
        String suffix = UUID.randomUUID().toString().substring(0, 12);
        jdbc.update("INSERT INTO users (id, google_sub, email, name) VALUES (?, ?, ?, ?)",
                userId, "sub-" + suffix, suffix + "@test.dev", "Test User");
        orgId = UuidV7.generate();
        jdbc.update("INSERT INTO organizations (id, name, slug, is_personal, owner_id) VALUES (?, ?, ?, ?, ?)",
                orgId, "Org " + suffix, "org-" + suffix, true, userId);
        jdbc.update("INSERT INTO organization_members (organization_id, user_id, org_role, created_at) "
                + "VALUES (?, ?, ?, now())", orgId, userId, "OWNER");
    }

    @Test
    void createReturnsRawTokenAndAuthenticates() {
        CreatedPat created = pats.create(userId, orgId, "My MCP token", "write");

        assertThat(created.token()).startsWith("vlr_pat_");
        assertThat(created.pat().scopes()).contains("read", "write");

        PatPrincipal principal = pats.authenticate(created.token()).orElseThrow();
        assertThat(principal.userId()).isEqualTo(userId);
        assertThat(principal.organizationId()).isEqualTo(orgId);
        assertThat(principal.hasScope("write")).isTrue();
        assertThat(principal.hasScope("read")).isTrue();
    }

    @Test
    void readScopeGrantsOnlyRead() {
        CreatedPat created = pats.create(userId, orgId, "Read only", "read");
        PatPrincipal principal = pats.authenticate(created.token()).orElseThrow();
        assertThat(principal.hasScope("read")).isTrue();
        assertThat(principal.hasScope("write")).isFalse();
    }

    @Test
    void listShowsActiveTokens() {
        pats.create(userId, orgId, "Token A", "write");
        List<PatView> list = pats.list(userId);
        assertThat(list).hasSize(1);
        assertThat(list.get(0).name()).isEqualTo("Token A");
    }

    @Test
    void revokeStopsAuthenticationAndDelisting() {
        CreatedPat created = pats.create(userId, orgId, "Doomed", "write");
        UUID patId = created.pat().id();

        pats.revoke(userId, patId);

        assertThat(pats.authenticate(created.token())).isEmpty();
        assertThat(pats.list(userId)).isEmpty();
    }

    @Test
    void unknownOrMalformedTokensDoNotAuthenticate() {
        assertThat(pats.authenticate("vlr_pat_totallymadeup")).isEmpty();
        assertThat(pats.authenticate("not-a-pat")).isEmpty();
        assertThat(pats.authenticate(null)).isEmpty();
    }

    @Test
    void creatingForAnOrgYouAreNotInIsForbidden() {
        // Org the user is NOT a member of (membership lives in organization_members, not owner_id).
        UUID strangerOrg = UuidV7.generate();
        jdbc.update("INSERT INTO organizations (id, name, slug, is_personal, owner_id) VALUES (?, ?, ?, ?, ?)",
                strangerOrg, "Other", "other-" + UUID.randomUUID().toString().substring(0, 8), true, userId);

        assertThatThrownBy(() -> pats.create(userId, strangerOrg, "Nope", "write"))
                .isInstanceOfSatisfying(AppException.class,
                        e -> assertThat(e.code()).isEqualTo(ErrorCode.FORBIDDEN));
    }
}
