package com.veloraa.auth.internal;

import com.veloraa.mail.api.NotificationFacade;
import com.veloraa.shared.error.AppException;
import com.veloraa.shared.tx.AfterCommit;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Email + password authentication, unified with Google accounts (one account per
 * email). Security properties:
 * <ul>
 *   <li>Passwords are BCrypt-hashed; login is timing-equalised and returns a generic
 *       error so emails can't be enumerated.</li>
 *   <li>A usable account's password is NEVER set via registration — only via the
 *       email-verified reset flow — so knowing an email can't take over an account.</li>
 *   <li>Verification / reset tokens are single-use, short-lived and hashed at rest.</li>
 *   <li>Password change and reset revoke ALL existing sessions.</li>
 *   <li>System emails are sent AFTER the DB transaction commits (never on rollback,
 *       never holding a transaction open across the network).</li>
 * </ul>
 */
@Service
public class PasswordAuthService {

    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    // Common misspellings of popular email domains -> the likely intended domain.
    private static final Map<String, String> SUSPICIOUS_DOMAINS = Map.ofEntries(
            Map.entry("gmai.com", "gmail.com"), Map.entry("gmial.com", "gmail.com"),
            Map.entry("gmal.com", "gmail.com"), Map.entry("gmaill.com", "gmail.com"),
            Map.entry("gnail.com", "gmail.com"), Map.entry("gamil.com", "gmail.com"),
            Map.entry("gmail.co", "gmail.com"), Map.entry("gmail.con", "gmail.com"),
            Map.entry("gmail.cm", "gmail.com"), Map.entry("gmail.om", "gmail.com"),
            Map.entry("yahooo.com", "yahoo.com"), Map.entry("yaho.com", "yahoo.com"),
            Map.entry("hotmial.com", "hotmail.com"), Map.entry("hotmal.com", "hotmail.com"),
            Map.entry("outlok.com", "outlook.com"), Map.entry("outloo.com", "outlook.com"),
            Map.entry("icloud.co", "icloud.com"), Map.entry("iclould.com", "icloud.com"));
    private static final Duration VERIFY_TTL = Duration.ofHours(24);
    private static final Duration RESET_TTL = Duration.ofHours(1);
    private static final Duration RESEND_THROTTLE = Duration.ofSeconds(60);
    private static final int MIN_PASSWORD = 8;
    private static final int MAX_PASSWORD = 200;

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final AuthTokenService authTokens;
    private final RefreshTokenService refreshTokens;
    private final JwtService jwt;
    private final UserProvisioningService provisioning;
    private final NotificationFacade notifications;
    private final LoginAttemptService loginAttempts;
    /** A fixed hash used to equalise login timing when no user/password exists. */
    private final String dummyHash;

    PasswordAuthService(UserRepository users, PasswordEncoder encoder, AuthTokenService authTokens,
                        RefreshTokenService refreshTokens, JwtService jwt,
                        UserProvisioningService provisioning, NotificationFacade notifications,
                        LoginAttemptService loginAttempts) {
        this.users = users;
        this.encoder = encoder;
        this.authTokens = authTokens;
        this.refreshTokens = refreshTokens;
        this.jwt = jwt;
        this.provisioning = provisioning;
        this.notifications = notifications;
        this.loginAttempts = loginAttempts;
        this.dummyHash = encoder.encode("not-a-real-password-timing-equaliser");
    }

    /** Create (or refresh an unverified) account and email a verification link. Always "succeeds" generically. */
    @Transactional
    public void register(String rawEmail, String name, String rawPassword) {
        String email = normalizeEmail(rawEmail);
        validateEmail(email);
        validateName(name);
        validatePassword(rawPassword);

        User existing = users.findByEmail(email).orElse(null);
        // An already-usable account (linked Google, or verified password) is left untouched:
        // we never overwrite its password here, and we don't reveal that the email exists.
        if (existing != null && (existing.getGoogleSub() != null
                || (existing.hasPassword() && existing.isEmailVerified()))) {
            return;
        }

        User user;
        if (existing == null) {
            user = users.save(User.forPassword(email, name.trim(), encoder.encode(rawPassword)));
        } else {
            // Re-registration before verifying: refresh name + password (the link still
            // goes only to the email's owner, so this can't be abused).
            existing.changeName(name.trim());
            existing.setPasswordHash(encoder.encode(rawPassword));
            user = existing;
        }
        user.acceptTerms(Instant.now()); // the registration form gates submission on the T&C checkbox
        emailVerificationLink(user);
    }

    /** Soft-delete + anonymize the account and revoke all sessions. Requires the current password if one is set. */
    @Transactional
    public void deleteAccount(UUID userId, String password) {
        User user = activeUser(userId);
        if (user.hasPassword() && (password == null || !encoder.matches(password, user.getPasswordHash()))) {
            throw AppException.validation("Enter your current password to delete your account.");
        }
        refreshTokens.revokeAllForUser(user.getId());
        user.softDelete();
    }

    /** Re-send a verification link for an unverified password account. Generic response. */
    @Transactional
    public void resendVerification(String rawEmail) {
        String email = normalizeEmail(rawEmail);
        User user = users.findByEmail(email).orElse(null);
        if (user == null || user.isEmailVerified() || !user.hasPassword() || !user.isActive()) {
            return;
        }
        emailVerificationLink(user);
    }

    /** Verify the email, provision the workspace, and log the user in. */
    @Transactional
    public AuthService.TokenPair verifyEmail(String rawToken) {
        UUID userId = authTokens.consume(rawToken, TokenPurpose.EMAIL_VERIFY);
        User user = activeUser(userId);
        user.markEmailVerified();
        // Provisions the workspace + signup bonus AND sends the welcome email on first provisioning.
        provisioning.ensureWorkspaceAndRole(user);
        return issueSession(user);
    }

    /** Password login. Timing-equalised; generic error; requires a verified email. */
    @Transactional
    public AuthService.TokenPair login(String rawEmail, String rawPassword) {
        String email = normalizeEmail(rawEmail);
        User user = users.findByEmail(email).orElse(null);
        if (user != null && user.isLocked(Instant.now())) {
            throw AppException.forbidden(
                    "Too many failed attempts. Try again in a few minutes, or reset your password.");
        }
        boolean ok;
        if (user == null || !user.hasPassword()) {
            encoder.matches(rawPassword == null ? "" : rawPassword, dummyHash); // equalise timing
            ok = false;
        } else {
            ok = rawPassword != null && encoder.matches(rawPassword, user.getPasswordHash());
        }
        if (!ok) {
            if (user != null) {
                loginAttempts.recordFailure(user.getId()); // commits independently of this rollback
            }
            throw AppException.unauthenticated("Invalid email or password.");
        }
        if (!user.isActive()) {
            throw AppException.forbidden("This account is suspended.");
        }
        if (!user.isEmailVerified()) {
            throw AppException.forbidden("Please verify your email before signing in.");
        }
        user.resetFailedLogins();
        return issueSession(user);
    }

    /** Email a reset link if the account exists. Always generic (no enumeration). Also lets a Google user set a password. */
    @Transactional
    public void requestPasswordReset(String rawEmail) {
        String email = normalizeEmail(rawEmail);
        User user = users.findByEmail(email).orElse(null);
        if (user == null || !user.isActive()) {
            return;
        }
        if (authTokens.issuedWithin(user.getId(), TokenPurpose.PASSWORD_RESET, RESEND_THROTTLE)) {
            return; // a reset link was just sent
        }
        String token = authTokens.issue(user.getId(), TokenPurpose.PASSWORD_RESET, RESET_TTL);
        String to = user.getEmail();
        String name = user.getName();
        AfterCommit.run(() -> notifications.sendPasswordReset(to, name, token));
    }

    /** Set a new password from a reset link, revoke all sessions, and log in fresh. */
    @Transactional
    public AuthService.TokenPair resetPassword(String rawToken, String newPassword) {
        validatePassword(newPassword);
        UUID userId = authTokens.consume(rawToken, TokenPurpose.PASSWORD_RESET);
        User user = activeUser(userId);
        user.setPasswordHash(encoder.encode(newPassword));
        user.markEmailVerified();                 // clicking the emailed link proves ownership
        provisioning.ensureWorkspaceAndRole(user); // self-heal if somehow unprovisioned
        refreshTokens.revokeAllForUser(user.getId());
        return issueSession(user);
    }

    /** Authenticated password change. Requires the current password if one is set; revokes other sessions. */
    @Transactional
    public AuthService.TokenPair changePassword(UUID userId, String oldPassword, String newPassword) {
        validatePassword(newPassword);
        User user = activeUser(userId);
        if (user.hasPassword()) {
            if (oldPassword == null || !encoder.matches(oldPassword, user.getPasswordHash())) {
                throw AppException.validation("Your current password is incorrect.");
            }
        }
        // else: a Google-only account is setting its first password while authenticated — allowed.
        user.setPasswordHash(encoder.encode(newPassword));
        refreshTokens.revokeAllForUser(user.getId());
        return issueSession(user); // keep THIS session alive with a fresh token family
    }

    // ---- internals ------------------------------------------------------------

    private void emailVerificationLink(User user) {
        if (authTokens.issuedWithin(user.getId(), TokenPurpose.EMAIL_VERIFY, RESEND_THROTTLE)) {
            return; // throttle: a verification email was just sent
        }
        String token = authTokens.issue(user.getId(), TokenPurpose.EMAIL_VERIFY, VERIFY_TTL);
        String to = user.getEmail();
        String name = user.getName();
        AfterCommit.run(() -> notifications.sendEmailVerification(to, name, token));
    }

    private User activeUser(UUID userId) {
        User user = users.findById(userId)
                .orElseThrow(() -> AppException.unauthenticated("Account not found."));
        if (!user.isActive()) {
            throw AppException.forbidden("This account is suspended.");
        }
        return user;
    }

    private AuthService.TokenPair issueSession(User user) {
        user.recordLogin(Instant.now());
        RefreshTokenService.Issued issued = refreshTokens.issueNewFamily(user.getId());
        String access = jwt.issueAccessToken(user.getId(), user.getEmail(), user.getPlatformRole());
        return new AuthService.TokenPair(access, jwt.accessTtlSeconds(), issued.rawToken(), issued.expiresAt());
    }

    private static String normalizeEmail(String email) {
        if (email == null) {
            throw AppException.validation("Email is required.");
        }
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private static void validateEmail(String email) {
        if (email.isBlank() || email.length() > 320 || !EMAIL.matcher(email).matches()) {
            throw AppException.validation("Enter a valid email address.");
        }
        int at = email.lastIndexOf('@');
        String domain = at >= 0 ? email.substring(at + 1) : "";
        String suggestion = SUSPICIOUS_DOMAINS.get(domain);
        if (suggestion != null) {
            throw AppException.validation("That email domain looks misspelled — did you mean @" + suggestion + "?");
        }
    }

    private static void validateName(String name) {
        if (name == null || name.isBlank() || name.trim().length() > 200) {
            throw AppException.validation("Name is required (max 200 characters).");
        }
    }

    private static void validatePassword(String password) {
        if (password == null || password.length() < MIN_PASSWORD || password.length() > MAX_PASSWORD) {
            throw AppException.validation("Password must be " + MIN_PASSWORD + "–" + MAX_PASSWORD + " characters.");
        }
    }
}
