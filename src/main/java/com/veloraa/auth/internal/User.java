package com.veloraa.auth.internal;

import com.veloraa.auth.api.PlatformRole;
import com.veloraa.shared.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

import java.time.Duration;
import java.time.Instant;

/**
 * A platform user. Accounts are unified per email: a user may sign in with Google
 * ({@code googleSub}), with an email + password ({@code passwordHash}), or both.
 * Password login requires a verified email ({@code emailVerified}).
 */
@Entity
@Table(name = "users")
public class User extends BaseEntity {

    /** Google subject id; null for password-only accounts. Updatable so Google can be linked later. */
    @Column(name = "google_sub")
    private String googleSub;

    @Column(name = "email", nullable = false)
    private String email;

    @Column(name = "name", nullable = false)
    private String name;

    @Column(name = "avatar_url")
    private String avatarUrl;

    /** BCrypt hash; null when the user has not set a password (Google-only account). */
    @Column(name = "password_hash")
    private String passwordHash;

    @Column(name = "email_verified", nullable = false)
    private boolean emailVerified = false;

    // Approximate, city-level location resolved from the sign-in IP (opt-in; see UserGeoService).
    @Column(name = "geo_city")
    private String geoCity;

    @Column(name = "geo_country")
    private String geoCountry;

    @Column(name = "geo_lat")
    private Double geoLat;

    @Column(name = "geo_lng")
    private Double geoLng;

    @Column(name = "geo_located_at")
    private Instant geoLocatedAt;

    @Column(name = "terms_accepted_at")
    private Instant termsAcceptedAt;

    @Column(name = "failed_login_count", nullable = false)
    private int failedLoginCount = 0;

    @Column(name = "locked_until")
    private Instant lockedUntil;

    @Column(name = "referral_code")
    private String referralCode;

    @Enumerated(EnumType.STRING)
    @Column(name = "platform_role", nullable = false)
    private PlatformRole platformRole = PlatformRole.USER;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private UserStatus status = UserStatus.ACTIVE;

    @Column(name = "last_login_at")
    private Instant lastLoginAt;

    protected User() {
    }

    /** Google-provisioned user (email is provider-verified). */
    public User(String googleSub, String email, String name, String avatarUrl) {
        this.googleSub = googleSub;
        this.email = email;
        this.name = name;
        this.avatarUrl = avatarUrl;
        this.emailVerified = true;
    }

    /** A new email + password account, not yet email-verified. */
    static User forPassword(String email, String name, String passwordHash) {
        User user = new User();
        user.email = email;
        user.name = name;
        user.passwordHash = passwordHash;
        user.emailVerified = false;
        return user;
    }

    public String getGoogleSub() {
        return googleSub;
    }

    public String getEmail() {
        return email;
    }

    public String getName() {
        return name;
    }

    public String getAvatarUrl() {
        return avatarUrl;
    }

    public PlatformRole getPlatformRole() {
        return platformRole;
    }

    public boolean isActive() {
        return status == UserStatus.ACTIVE;
    }

    public boolean isEmailVerified() {
        return emailVerified;
    }

    /** When the approximate location was last resolved (null if never). Drives the geo refresh throttle. */
    Instant getGeoLocatedAt() {
        return geoLocatedAt;
    }

    public boolean hasPassword() {
        return passwordHash != null && !passwordHash.isBlank();
    }

    /** Package-private: only the auth services compare/clear this. */
    String getPasswordHash() {
        return passwordHash;
    }

    public void recordLogin(Instant when) {
        this.lastLoginAt = when;
    }

    /** Refresh profile fields from the identity provider on each Google login. */
    public void updateProfile(String name, String avatarUrl) {
        this.name = name;
        this.avatarUrl = avatarUrl;
    }

    /** User-driven display-name change (profile settings). */
    void changeName(String name) {
        this.name = name;
    }

    void setPasswordHash(String passwordHash) {
        this.passwordHash = passwordHash;
    }

    void markEmailVerified() {
        this.emailVerified = true;
    }

    /** Link a Google identity onto an existing (password) account with the same email. */
    void attachGoogleSub(String googleSub) {
        this.googleSub = googleSub;
        this.emailVerified = true;
    }

    void applyPlatformRole(PlatformRole platformRole) {
        this.platformRole = platformRole;
    }

    public String getReferralCode() {
        return referralCode;
    }

    void setReferralCode(String referralCode) {
        this.referralCode = referralCode;
    }

    // ---- terms acceptance -----------------------------------------------------

    Instant getTermsAcceptedAt() {
        return termsAcceptedAt;
    }

    void acceptTerms(Instant when) {
        this.termsAcceptedAt = when;
    }

    // ---- brute-force lockout --------------------------------------------------

    boolean isLocked(Instant now) {
        return lockedUntil != null && now.isBefore(lockedUntil);
    }

    /** Count a failed password attempt; lock the account once {@code maxFailures} is reached. */
    void registerFailedLogin(int maxFailures, Duration lockFor) {
        this.failedLoginCount += 1;
        if (this.failedLoginCount >= maxFailures) {
            this.lockedUntil = Instant.now().plus(lockFor);
            this.failedLoginCount = 0;
        }
    }

    void resetFailedLogins() {
        this.failedLoginCount = 0;
        this.lockedUntil = null;
    }

    // ---- soft delete ----------------------------------------------------------

    /** Anonymize PII and mark the account deleted. It can no longer authenticate. */
    void softDelete() {
        this.status = UserStatus.DELETED;
        this.email = "deleted+" + getId() + "@deleted.invalid";
        this.name = "Deleted user";
        this.passwordHash = null;
        this.googleSub = null;
        this.avatarUrl = null;
        this.emailVerified = false;
        this.geoCity = null;
        this.geoCountry = null;
        this.geoLat = null;
        this.geoLng = null;
        this.geoLocatedAt = null;
        this.failedLoginCount = 0;
        this.lockedUntil = null;
    }
}
