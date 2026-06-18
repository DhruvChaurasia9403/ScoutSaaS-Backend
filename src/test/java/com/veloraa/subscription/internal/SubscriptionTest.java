package com.veloraa.subscription.internal;

import com.veloraa.mail.api.NotificationFacade;
import com.veloraa.shared.id.UuidV7;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;

/** The 3-days-out renewal reminder: fires once per period for orgs in the window, idempotently. */
@SpringBootTest
@ActiveProfiles("local")
class SubscriptionTest {

    @Autowired
    private SubscriptionService subscriptions;
    @Autowired
    private JdbcTemplate jdbc;

    @MockitoBean
    private NotificationFacade notifications;

    @BeforeEach
    void reset() {
        jdbc.execute("TRUNCATE TABLE users CASCADE"); // cascades orgs -> subscriptions + members
    }

    @Test
    void remindsOrgsExpiringWithinThreeDaysOnceThenIsIdempotent() {
        UUID owner = seedOwner("owner@test.dev");
        UUID org = seedOrgWithOwner(owner);
        seedSubscription(org, "PRO", Instant.now().plus(2, ChronoUnit.DAYS)); // inside the 3-day window

        assertThat(subscriptions.remindExpiringSoon()).isEqualTo(1);
        verify(notifications, times(1)).sendRenewalReminder(
                eq("owner@test.dev"), any(), eq("Pro"), anyInt(), anyString(), anyInt());

        // Already reminded for this period — a second sweep does nothing.
        assertThat(subscriptions.remindExpiringSoon()).isZero();
        verifyNoMoreInteractions(notifications);
    }

    @Test
    void doesNotRemindWhenPeriodEndsBeyondTheWindow() {
        UUID owner = seedOwner("late@test.dev");
        UUID org = seedOrgWithOwner(owner);
        seedSubscription(org, "PRO", Instant.now().plus(10, ChronoUnit.DAYS));

        assertThat(subscriptions.remindExpiringSoon()).isZero();
        verifyNoInteractions(notifications);
    }

    // ---- seeds ----------------------------------------------------------------

    private UUID seedOwner(String email) {
        UUID userId = UuidV7.generate();
        String suffix = UUID.randomUUID().toString().substring(0, 12);
        jdbc.update("INSERT INTO users (id, google_sub, email, name) VALUES (?, ?, ?, ?)",
                userId, "sub-" + suffix, email, "Owner");
        return userId;
    }

    private UUID seedOrgWithOwner(UUID ownerId) {
        UUID orgId = UuidV7.generate();
        String suffix = UUID.randomUUID().toString().substring(0, 12);
        jdbc.update("INSERT INTO organizations (id, name, slug, is_personal, owner_id) VALUES (?, ?, ?, ?, ?)",
                orgId, "Org " + suffix, "org-" + suffix, true, ownerId);
        jdbc.update("INSERT INTO organization_members (organization_id, user_id, org_role, created_at) "
                + "VALUES (?, ?, ?, now())", orgId, ownerId, "OWNER");
        return orgId;
    }

    private void seedSubscription(UUID orgId, String planCode, Instant periodEnd) {
        jdbc.update("INSERT INTO subscriptions (id, organization_id, plan_code, current_period_end) "
                + "VALUES (?, ?, ?, ?)", UuidV7.generate(), orgId, planCode, Timestamp.from(periodEnd));
    }
}
