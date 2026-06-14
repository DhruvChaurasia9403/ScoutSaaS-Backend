package com.veloraa.auth.internal;

import com.veloraa.auth.api.PlatformRole;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;

import io.jsonwebtoken.security.Keys;

/**
 * Issues and verifies short-lived HS256 access tokens. The SPA keeps these in
 * memory only; long-lived sessions live in the rotating refresh-token cookie.
 */
@Service
public class JwtService {

    /** HS256 needs >= 256 bits of key. Below this {@code Keys.hmacShaKeyFor} also rejects it. */
    private static final int MIN_SECRET_BYTES = 32;

    private final SecretKey key;
    private final Duration accessTtl;

    JwtService(AuthProperties properties) {
        // Fail fast on a missing/weak secret: the entire auth model (including the
        // platform ADMIN role) is trusted from this one symmetric key, so booting on a
        // blank or short secret must be impossible. The prod-only check that the secret
        // is not the committed dev default lives in StartupSecretsValidator.
        String secret = properties.getJwt().getSecret();
        if (secret == null || secret.isBlank()) {
            throw new IllegalStateException(
                    "JWT secret is not configured. Set the JWT_SECRET environment variable to a random value "
                            + "of at least " + MIN_SECRET_BYTES + " characters.");
        }
        int bytes = secret.getBytes(StandardCharsets.UTF_8).length;
        if (bytes < MIN_SECRET_BYTES) {
            throw new IllegalStateException(
                    "JWT secret is too short (" + bytes + " bytes). HS256 requires at least "
                            + MIN_SECRET_BYTES + " bytes; use a longer JWT_SECRET.");
        }
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.accessTtl = properties.getJwt().getAccessTtl();
    }

    public String issueAccessToken(UUID userId, String email, PlatformRole role) {
        Instant now = Instant.now();
        return Jwts.builder()
                .subject(userId.toString())
                .claim("email", email)
                .claim("role", role.name())
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(accessTtl)))
                .signWith(key)
                .compact();
    }

    /** Verifies signature + expiry and extracts the principal. Throws {@code JwtException} if invalid. */
    public AccessToken parse(String token) {
        Claims claims = Jwts.parser()
                .verifyWith(key)
                .build()
                .parseSignedClaims(token)
                .getPayload();
        return new AccessToken(
                UUID.fromString(claims.getSubject()),
                claims.get("email", String.class),
                PlatformRole.valueOf(claims.get("role", String.class)));
    }

    public long accessTtlSeconds() {
        return accessTtl.toSeconds();
    }

    /** The verified contents of an access token. */
    public record AccessToken(UUID userId, String email, PlatformRole role) {
    }
}
