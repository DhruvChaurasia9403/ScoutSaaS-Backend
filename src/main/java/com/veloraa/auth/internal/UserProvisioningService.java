package com.veloraa.auth.internal;

import com.veloraa.alerts.api.AlertCategory;
import com.veloraa.alerts.api.AlertFacade;
import com.veloraa.alerts.api.AlertSeverity;
import com.veloraa.auth.api.PlatformRole;
import com.veloraa.credit.api.CreditFacade;
import com.veloraa.credit.api.CreditSource;
import com.veloraa.mail.api.NotificationFacade;
import com.veloraa.org.api.OrgFacade;
import com.veloraa.shared.tx.AfterCommit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

/**
 * Finds or creates the user behind an identity and ensures their workspace exists.
 *
 * <p>Accounts are UNIFIED per email: signing in with Google for an email that already
 * has a password account links the two (and vice-versa) rather than creating a
 * duplicate. The personal organization + signup-bonus credits are provisioned exactly
 * once per user (idempotent on the user id), so they are granted when the user first
 * becomes active — Google's first sign-in, or email verification for a password user.
 */
@Service
public class UserProvisioningService {

    private final UserRepository users;
    private final OrgFacade organizations;
    private final CreditFacade credits;
    private final NotificationFacade notifications;
    private final ReferralService referrals;
    private final AuthProperties properties;
    private final AlertFacade alerts;

    UserProvisioningService(UserRepository users, OrgFacade organizations, CreditFacade credits,
                            NotificationFacade notifications, ReferralService referrals, AuthProperties properties,
                            AlertFacade alerts) {
        this.users = users;
        this.organizations = organizations;
        this.credits = credits;
        this.notifications = notifications;
        this.referrals = referrals;
        this.properties = properties;
        this.alerts = alerts;
    }

    @Transactional
    public ProvisionedUser provision(GoogleUser google) {
        // 1. Returning Google user.
        User user = users.findByGoogleSub(google.sub()).orElse(null);
        if (user != null) {
            user.updateProfile(google.name(), google.picture());
            user.recordLogin(Instant.now());
            ensureWorkspaceAndRole(user);
            return toProvisioned(user);
        }
        // 2. No Google match, but the email already exists (password account) -> link them.
        user = users.findByEmail(google.email()).orElse(null);
        if (user != null) {
            user.attachGoogleSub(google.sub());
            user.updateProfile(google.name(), google.picture());
            user.recordLogin(Instant.now());
            ensureWorkspaceAndRole(user);
            return toProvisioned(user);
        }
        // 3. Brand-new Google user.
        user = users.save(new User(google.sub(), google.email(), google.name(), google.picture()));
        user.recordLogin(Instant.now());
        ensureWorkspaceAndRole(user);
        return toProvisioned(user);
    }

    /**
     * Apply the admin allowlist and ensure the user has a personal org + signup bonus.
     * Idempotent: the bonus grant is keyed on the user id and the org is created only
     * when the user has no membership yet. Safe to call on every authentication.
     */
    @Transactional
    void ensureWorkspaceAndRole(User user) {
        applyAdminAllowlist(user);
        if (user.getTermsAcceptedAt() == null) {
            // Google / email users accept via the notice on the sign-in screen.
            user.acceptTerms(Instant.now());
        }
        referrals.ensureReferralCode(user); // give every user a shareable code

        if (!organizations.listMembershipsForUser(user.getId()).isEmpty()) {
            return; // already provisioned
        }
        String orgName = (user.getName() != null && !user.getName().isBlank()) ? user.getName() : user.getEmail();
        UUID organizationId = organizations.createPersonalOrganization(user.getId(), orgName, user.getEmail());
        credits.grant(
                organizationId,
                properties.getSignupBonusCredits(),
                CreditSource.SIGNUP_BONUS,
                null,
                Instant.now().plus(properties.getSignupBonusTtl()),
                "signup-bonus:" + user.getId());

        // First-time provisioning => welcome email + a "new signup" alert for platform admins
        // (after commit, best-effort). Covers both Google first sign-in and email/password verification.
        String to = user.getEmail();
        String name = user.getName();
        UUID newUserId = user.getId();
        String who = (name != null && !name.isBlank()) ? name + " (" + to + ")" : to;
        AfterCommit.run(() -> {
            notifications.sendWelcome(to, name);
            // Don't notify the new user themselves if they happen to be an allowlisted admin.
            var adminIds = users.findAdminIds().stream().filter(id -> !id.equals(newUserId)).toList();
            alerts.toUsers(adminIds, null, AlertCategory.PLATFORM, AlertSeverity.INFO,
                    "NEW_SIGNUP", "New signup", who + " just joined ScoutSaaS.", "/admin");
        });
    }

    /** Promote operator/founder accounts to platform ADMIN (config allowlist). Never auto-demotes. */
    private void applyAdminAllowlist(User user) {
        if (user.getPlatformRole() != PlatformRole.ADMIN && user.getEmail() != null
                && properties.getAdminEmails().stream().anyMatch(email -> email.equalsIgnoreCase(user.getEmail()))) {
            user.applyPlatformRole(PlatformRole.ADMIN);
        }
    }

    private static ProvisionedUser toProvisioned(User user) {
        return new ProvisionedUser(user.getId(), user.getEmail(), user.getPlatformRole());
    }
}
