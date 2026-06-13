package com.veloraa.auth.internal;

import com.veloraa.auth.api.PlatformRole;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;

import static org.assertj.core.api.Assertions.assertThat;

/** Founder/operator emails in the allowlist are promoted to platform ADMIN on sign-in. */
@SpringBootTest
@ActiveProfiles("local")
@TestPropertySource(properties = "veloraa.auth.admin-emails=founder@promo.dev,ops@promo.dev")
class AdminPromotionTest {

    @Autowired
    private UserProvisioningService provisioning;
    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void reset() {
        jdbc.execute("TRUNCATE TABLE users CASCADE");
    }

    @Test
    void allowlistedEmailBecomesPlatformAdmin() {
        ProvisionedUser user = provisioning.provision(
                new GoogleUser("sub-founder", "founder@promo.dev", "Founder", null));
        assertThat(user.role()).isEqualTo(PlatformRole.ADMIN);
    }

    @Test
    void ordinaryEmailStaysUser() {
        ProvisionedUser user = provisioning.provision(
                new GoogleUser("sub-random", "random@user.dev", "Random", null));
        assertThat(user.role()).isEqualTo(PlatformRole.USER);
    }
}
