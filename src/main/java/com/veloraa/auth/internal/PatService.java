package com.veloraa.auth.internal;

import com.veloraa.auth.api.CreatedPat;
import com.veloraa.auth.api.PatFacade;
import com.veloraa.auth.api.PatPrincipal;
import com.veloraa.auth.api.PatView;
import com.veloraa.org.api.OrgAccessFacade;
import com.veloraa.org.api.OrgRole;
import com.veloraa.shared.error.AppException;
import com.veloraa.subscription.api.Feature;
import com.veloraa.subscription.api.SubscriptionFacade;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Personal access tokens. The raw token ({@code vlr_pat_<random>}) is returned once
 * at creation; only its SHA-256 hash is stored. Each PAT is org-scoped and carries
 * a permission level ("read" or "write", write implying read).
 */
@Service
class PatService implements PatFacade {

    private static final String TOKEN_PREFIX = "vlr_pat_";
    /** PATs are never open-ended — every token expires so a leaked one has a bounded blast radius. */
    private static final long DEFAULT_TTL_DAYS = 90;

    private final PersonalAccessTokenRepository tokens;
    private final OrgAccessFacade orgAccess;
    private final SubscriptionFacade subscriptions;
    private final SecureRandom random = new SecureRandom();

    PatService(PersonalAccessTokenRepository tokens, OrgAccessFacade orgAccess, SubscriptionFacade subscriptions) {
        this.tokens = tokens;
        this.orgAccess = orgAccess;
        this.subscriptions = subscriptions;
    }

    @Override
    @Transactional
    public CreatedPat create(UUID userId, UUID organizationId, String name, String scopeLevel) {
        orgAccess.require(organizationId, userId, OrgRole.MEMBER);
        if (!subscriptions.entitled(organizationId, Feature.API)) {
            throw AppException.forbidden("API access (personal access tokens + MCP) is a Scale feature — upgrade your plan to use it.");
        }
        if (name == null || name.isBlank()) {
            throw AppException.validation("Token name is required.");
        }
        String[] scopes = "write".equalsIgnoreCase(scopeLevel)
                ? new String[] {"read", "write"}
                : new String[] {"read"};

        // Mandatory expiry — a leaked token self-revokes after the TTL.
        Instant expiresAt = Instant.now().plus(DEFAULT_TTL_DAYS, ChronoUnit.DAYS);
        String raw = TOKEN_PREFIX + randomToken();
        PersonalAccessToken saved = tokens.save(new PersonalAccessToken(
                userId, organizationId, name.strip(), sha256(raw), scopes, expiresAt));
        return new CreatedPat(raw, toView(saved));
    }

    @Override
    @Transactional(readOnly = true)
    public List<PatView> list(UUID userId) {
        return tokens.findByUserIdAndRevokedAtIsNullOrderByCreatedAtDesc(userId).stream()
                .map(PatService::toView).toList();
    }

    @Override
    @Transactional
    public void revoke(UUID userId, UUID patId) {
        tokens.findByIdAndUserId(patId, userId).ifPresent(pat -> pat.revoke(Instant.now()));
    }

    @Override
    @Transactional
    public Optional<PatPrincipal> authenticate(String rawToken) {
        if (rawToken == null || !rawToken.startsWith(TOKEN_PREFIX)) {
            return Optional.empty();
        }
        PersonalAccessToken pat = tokens.findByTokenHash(sha256(rawToken)).orElse(null);
        Instant now = Instant.now();
        if (pat == null || pat.isRevoked() || pat.isExpired(now)) {
            return Optional.empty();
        }
        // Re-check the API entitlement on every call so a downgrade instantly disables MCP/PAT use.
        if (!subscriptions.entitled(pat.getOrganizationId(), Feature.API)) {
            return Optional.empty();
        }
        pat.markUsed(now);
        return Optional.of(new PatPrincipal(pat.getUserId(), pat.getOrganizationId(), List.of(pat.getScopes())));
    }

    private static PatView toView(PersonalAccessToken pat) {
        return new PatView(pat.getId(), pat.getOrganizationId(), pat.getName(),
                List.of(pat.getScopes()), pat.getLastUsedAt(), pat.getExpiresAt(), pat.getCreatedAt());
    }

    private String randomToken() {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String sha256(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }
}
