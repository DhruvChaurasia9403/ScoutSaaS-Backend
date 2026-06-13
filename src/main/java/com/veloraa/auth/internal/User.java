package com.veloraa.auth.internal;

import com.veloraa.auth.api.PlatformRole;
import com.veloraa.shared.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

import java.time.Instant;

/** A platform user, identified by their Google {@code sub}. */
@Entity
@Table(name = "users")
public class User extends BaseEntity {

    @Column(name = "google_sub", nullable = false, updatable = false)
    private String googleSub;

    @Column(name = "email", nullable = false)
    private String email;

    @Column(name = "name", nullable = false)
    private String name;

    @Column(name = "avatar_url")
    private String avatarUrl;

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

    public User(String googleSub, String email, String name, String avatarUrl) {
        this.googleSub = googleSub;
        this.email = email;
        this.name = name;
        this.avatarUrl = avatarUrl;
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

    public void recordLogin(Instant when) {
        this.lastLoginAt = when;
    }

    /** Refresh profile fields from the identity provider on each login. */
    public void updateProfile(String name, String avatarUrl) {
        this.name = name;
        this.avatarUrl = avatarUrl;
    }

    void applyPlatformRole(PlatformRole platformRole) {
        this.platformRole = platformRole;
    }
}
