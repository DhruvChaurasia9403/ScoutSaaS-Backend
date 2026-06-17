package com.veloraa.auth.internal;

import com.veloraa.auth.api.PlatformRole;
import com.veloraa.credit.api.CreditFacade;
import com.veloraa.org.api.OrgAccessFacade;
import com.veloraa.org.api.OrgFacade;
import com.veloraa.org.api.OrgMembershipView;
import com.veloraa.org.api.OrgRole;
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
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Core auth/org behaviour, exercised through the services directly (no Google,
 * no HTTP). Lives in the internal package to reach package-private types.
 */
@SpringBootTest
@ActiveProfiles("local")
class AuthCoreTest {

    @Autowired
    private UserProvisioningService provisioning;
    @Autowired
    private JwtService jwt;
    @Autowired
    private RefreshTokenService refreshTokens;
    @Autowired
    private OrgFacade organizations;
    @Autowired
    private OrgAccessFacade orgAccess;
    @Autowired
    private CreditFacade credits;
    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void reset() {
        jdbc.execute("TRUNCATE TABLE users CASCADE");
    }

    private static GoogleUser google(String sub) {
        return new GoogleUser(sub, sub + "@test.dev", "User " + sub, null);
    }

    @Test
    void provisioningCreatesUserPersonalOrgAndSignupBonus() {
        ProvisionedUser user = provisioning.provision(google("sub-1"));

        List<OrgMembershipView> memberships = organizations.listMembershipsForUser(user.userId());
        assertThat(memberships).hasSize(1);
        OrgMembershipView personal = memberships.get(0);
        assertThat(personal.role()).isEqualTo(OrgRole.OWNER);
        assertThat(personal.personal()).isTrue();
        assertThat(credits.balance(personal.organizationId())).isEqualTo(25);
    }

    @Test
    void provisioningIsIdempotentForReturningUser() {
        ProvisionedUser first = provisioning.provision(google("sub-2"));
        ProvisionedUser second = provisioning.provision(google("sub-2"));

        assertThat(second.userId()).isEqualTo(first.userId());
        List<OrgMembershipView> memberships = organizations.listMembershipsForUser(first.userId());
        assertThat(memberships).hasSize(1);
        // The signup bonus is granted exactly once, not on every login.
        assertThat(credits.balance(memberships.get(0).organizationId())).isEqualTo(25);
    }

    @Test
    void jwtRoundTrips() {
        UUID userId = UuidV7.generate();
        String token = jwt.issueAccessToken(userId, "a@test.dev", PlatformRole.USER);

        JwtService.AccessToken parsed = jwt.parse(token);
        assertThat(parsed.userId()).isEqualTo(userId);
        assertThat(parsed.email()).isEqualTo("a@test.dev");
        assertThat(parsed.role()).isEqualTo(PlatformRole.USER);
    }

    @Test
    void jwtRejectsGarbage() {
        assertThatThrownBy(() -> jwt.parse("not-a-real-token")).isInstanceOf(Exception.class);
    }

    @Test
    void refreshTokenRotates() {
        UUID userId = provisioning.provision(google("rt-1")).userId();
        RefreshTokenService.Issued issued = refreshTokens.issueNewFamily(userId);

        RefreshTokenService.Rotated rotated = refreshTokens.rotate(issued.rawToken());
        assertThat(rotated.rawToken()).isNotEqualTo(issued.rawToken());
        // the freshly rotated token can itself be rotated again
        assertThatCode(() -> refreshTokens.rotate(rotated.rawToken())).doesNotThrowAnyException();
    }

    @Test
    void refreshTokenReuseBurnsTheFamily() {
        UUID userId = provisioning.provision(google("rt-2")).userId();
        RefreshTokenService.Issued issued = refreshTokens.issueNewFamily(userId);
        RefreshTokenService.Rotated rotated = refreshTokens.rotate(issued.rawToken());

        // Reusing the already-rotated original is treated as theft.
        assertThatThrownBy(() -> refreshTokens.rotate(issued.rawToken()))
                .isInstanceOfSatisfying(AppException.class,
                        e -> assertThat(e.code()).isEqualTo(ErrorCode.UNAUTHENTICATED));
        // ...and the whole family is now dead, including the latest valid token.
        assertThatThrownBy(() -> refreshTokens.rotate(rotated.rawToken()))
                .isInstanceOf(AppException.class);
    }

    @Test
    void orgAccessEnforcesMembershipAndRole() {
        ProvisionedUser user = provisioning.provision(google("sub-3"));
        UUID orgId = organizations.listMembershipsForUser(user.userId()).get(0).organizationId();

        assertThatCode(() -> orgAccess.require(orgId, user.userId(), OrgRole.OWNER)).doesNotThrowAnyException();
        assertThatThrownBy(() -> orgAccess.require(orgId, UuidV7.generate(), OrgRole.MEMBER))
                .isInstanceOfSatisfying(AppException.class,
                        e -> assertThat(e.code()).isEqualTo(ErrorCode.FORBIDDEN));
    }
}
