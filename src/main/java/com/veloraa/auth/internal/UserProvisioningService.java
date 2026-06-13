package com.veloraa.auth.internal;

import com.veloraa.auth.api.PlatformRole;
import com.veloraa.credit.api.CreditFacade;
import com.veloraa.credit.api.CreditSource;
import com.veloraa.org.api.OrgFacade;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

/**
 * Finds or creates the user behind a Google identity. On first sign-in it also
 * provisions a personal organization and grants the signup-bonus credits - all in
 * one transaction. The bonus uses an idempotency key tied to the Google {@code sub}
 * so it can never be granted twice for the same account.
 */
@Service
public class UserProvisioningService {

    private final UserRepository users;
    private final OrgFacade organizations;
    private final CreditFacade credits;
    private final AuthProperties properties;

    UserProvisioningService(UserRepository users, OrgFacade organizations, CreditFacade credits,
                            AuthProperties properties) {
        this.users = users;
        this.organizations = organizations;
        this.credits = credits;
        this.properties = properties;
    }

    @Transactional
    public ProvisionedUser provision(GoogleUser google) {
        User user = users.findByGoogleSub(google.sub()).orElse(null);
        if (user != null) {
            user.updateProfile(google.name(), google.picture());
            user.recordLogin(Instant.now());
            applyAdminAllowlist(user);
            return toProvisioned(user);
        }

        user = users.save(new User(google.sub(), google.email(), google.name(), google.picture()));
        user.recordLogin(Instant.now());
        applyAdminAllowlist(user);

        UUID organizationId = organizations.createPersonalOrganization(
                user.getId(), defaultOrgName(google), google.email());
        credits.grant(
                organizationId,
                properties.getSignupBonusCredits(),
                CreditSource.SIGNUP_BONUS,
                null,
                Instant.now().plus(properties.getSignupBonusTtl()),
                "signup-bonus:" + google.sub());
        return toProvisioned(user);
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

    private static String defaultOrgName(GoogleUser google) {
        return google.name() != null && !google.name().isBlank() ? google.name() : google.email();
    }
}
