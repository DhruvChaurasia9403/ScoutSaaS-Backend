package com.veloraa.auth.internal;

import com.veloraa.auth.api.PlatformRole;
import com.veloraa.org.api.OrgFacade;
import com.veloraa.org.api.OrgMembershipView;
import com.veloraa.shared.error.AppException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Orchestrates the login lifecycle. The external Google call happens outside any
 * transaction; provisioning and refresh-token issuance each run in their own
 * (so we never hold a DB transaction open across a network round-trip).
 */
@Service
public class AuthService {

    private final GoogleIdentityClient google;
    private final UserProvisioningService provisioning;
    private final JwtService jwt;
    private final RefreshTokenService refreshTokens;
    private final UserRepository users;
    private final OrgFacade organizations;

    AuthService(GoogleIdentityClient google, UserProvisioningService provisioning, JwtService jwt,
                RefreshTokenService refreshTokens, UserRepository users, OrgFacade organizations) {
        this.google = google;
        this.provisioning = provisioning;
        this.jwt = jwt;
        this.refreshTokens = refreshTokens;
        this.users = users;
        this.organizations = organizations;
    }

    public String authorizationUrl(String state) {
        return google.authorizationUrl(state);
    }

    /** Complete the OAuth callback: identify the user, provision them, and mint tokens. */
    public TokenPair completeLogin(String code) {
        GoogleUser identity = google.exchangeCodeForUser(code);
        ProvisionedUser user = provisioning.provision(identity);
        RefreshTokenService.Issued issued = refreshTokens.issueNewFamily(user.userId());
        String access = jwt.issueAccessToken(user.userId(), user.email(), user.role());
        return new TokenPair(access, jwt.accessTtlSeconds(), issued.rawToken(), issued.expiresAt());
    }

    /** Rotate the refresh token and issue a fresh access token. */
    public TokenPair refresh(String rawRefreshToken) {
        RefreshTokenService.Rotated rotated = refreshTokens.rotate(rawRefreshToken);
        User user = users.findById(rotated.userId())
                .orElseThrow(() -> AppException.unauthenticated("User no longer exists."));
        if (!user.isActive()) {
            throw AppException.forbidden("This account is suspended.");
        }
        String access = jwt.issueAccessToken(user.getId(), user.getEmail(), user.getPlatformRole());
        return new TokenPair(access, jwt.accessTtlSeconds(), rotated.rawToken(), rotated.expiresAt());
    }

    public void logout(String rawRefreshToken) {
        if (rawRefreshToken != null && !rawRefreshToken.isBlank()) {
            refreshTokens.revokeFamilyOf(rawRefreshToken);
        }
    }

    @Transactional(readOnly = true)
    public MeView me(UUID userId) {
        User user = users.findById(userId)
                .orElseThrow(() -> AppException.unauthenticated("User not found."));
        return new MeView(user.getId(), user.getEmail(), user.getName(), user.getAvatarUrl(),
                user.getPlatformRole(), organizations.listMembershipsForUser(userId));
    }

    /** Update the user's display name (used on outreach sign-offs and the profile UI). */
    @Transactional
    public MeView updateProfile(UUID userId, String name) {
        if (name == null || name.isBlank() || name.trim().length() > 200) {
            throw AppException.validation("Name is required (max 200 characters).");
        }
        User user = users.findById(userId)
                .orElseThrow(() -> AppException.unauthenticated("User not found."));
        user.changeName(name.trim());
        return new MeView(user.getId(), user.getEmail(), user.getName(), user.getAvatarUrl(),
                user.getPlatformRole(), organizations.listMembershipsForUser(userId));
    }

    /** A user's own data, for the GDPR/DPDP "download my data" export. */
    @Transactional(readOnly = true)
    public AccountExport exportData(UUID userId) {
        User user = users.findById(userId)
                .orElseThrow(() -> AppException.unauthenticated("User not found."));
        return new AccountExport(user.getId(), user.getEmail(), user.getName(), user.getAvatarUrl(),
                user.getPlatformRole(), user.isEmailVerified(), user.getTermsAcceptedAt(),
                organizations.listMembershipsForUser(userId));
    }

    /** Access token (for the body) + refresh token (for the cookie). */
    public record TokenPair(String accessToken, long accessExpiresInSeconds,
                            String refreshToken, Instant refreshExpiresAt) {
    }

    public record AccountExport(UUID id, String email, String name, String avatarUrl, PlatformRole role,
                                boolean emailVerified, Instant termsAcceptedAt,
                                List<OrgMembershipView> organizations) {
    }

    public record MeView(UUID id, String email, String name, String avatarUrl, PlatformRole role,
                         List<OrgMembershipView> organizations) {
    }
}
