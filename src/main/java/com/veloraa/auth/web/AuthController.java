package com.veloraa.auth.web;

import com.veloraa.auth.api.AuthPrincipal;
import com.veloraa.auth.internal.AuthProperties;
import com.veloraa.auth.internal.AuthService;
import com.veloraa.shared.error.AppException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;

/**
 * Auth endpoints. Login flow: {@code GET /google} -> Google consent ->
 * {@code GET /google/callback} sets the refresh cookie and redirects to the SPA.
 * The SPA then calls {@code POST /token/refresh} (cookie-based) to obtain an
 * in-memory access token. The access token is never placed in a URL.
 */
@RestController
@RequestMapping("/api/v1/auth")
class AuthController {

    private static final String STATE_COOKIE = "veloraa_oauth_state";
    private static final String STATE_COOKIE_PATH = "/api/v1/auth";

    private final AuthService authService;
    private final AuthProperties properties;
    private final SecureRandom random = new SecureRandom();

    AuthController(AuthService authService, AuthProperties properties) {
        this.authService = authService;
        this.properties = properties;
    }

    @GetMapping("/google")
    ResponseEntity<Void> startGoogleLogin() {
        String state = randomState();
        ResponseCookie stateCookie = baseCookie(STATE_COOKIE, state)
                .path(STATE_COOKIE_PATH)
                .maxAge(Duration.ofMinutes(10))
                .build();
        return ResponseEntity.status(HttpStatus.FOUND)
                .header(HttpHeaders.SET_COOKIE, stateCookie.toString())
                .location(URI.create(authService.authorizationUrl(state)))
                .build();
    }

    @GetMapping("/google/callback")
    ResponseEntity<Void> googleCallback(@RequestParam String code,
                                        @RequestParam(required = false) String state,
                                        @CookieValue(name = STATE_COOKIE, required = false) String expectedState) {
        if (expectedState == null || !expectedState.equals(state)) {
            throw AppException.unauthenticated("Invalid or missing OAuth state.");
        }
        AuthService.TokenPair tokens = authService.completeLogin(code);
        return ResponseEntity.status(HttpStatus.FOUND)
                .header(HttpHeaders.SET_COOKIE, refreshCookie(tokens.refreshToken(), tokens.refreshExpiresAt()).toString())
                .header(HttpHeaders.SET_COOKIE, expireCookie(STATE_COOKIE, STATE_COOKIE_PATH).toString())
                .location(URI.create(properties.getFrontendRedirect()))
                .build();
    }

    @PostMapping("/token/refresh")
    ResponseEntity<TokenResponse> refresh(HttpServletRequest request) {
        String refreshToken = readCookie(request, properties.getRefresh().getCookieName());
        if (refreshToken == null) {
            throw AppException.unauthenticated("No refresh token present.");
        }
        AuthService.TokenPair tokens = authService.refresh(refreshToken);
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, refreshCookie(tokens.refreshToken(), tokens.refreshExpiresAt()).toString())
                .body(new TokenResponse(tokens.accessToken(), tokens.accessExpiresInSeconds()));
    }

    @PostMapping("/logout")
    ResponseEntity<Void> logout(HttpServletRequest request) {
        authService.logout(readCookie(request, properties.getRefresh().getCookieName()));
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, expireCookie(properties.getRefresh().getCookieName(), STATE_COOKIE_PATH).toString())
                .build();
    }

    @GetMapping("/me")
    AuthService.MeView me(@AuthenticationPrincipal AuthPrincipal principal) {
        return authService.me(principal.userId());
    }

    // ---- helpers --------------------------------------------------------------

    private ResponseCookie refreshCookie(String value, Instant expiresAt) {
        return baseCookie(properties.getRefresh().getCookieName(), value)
                .path(STATE_COOKIE_PATH)
                .maxAge(Duration.between(Instant.now(), expiresAt))
                .build();
    }

    private ResponseCookie expireCookie(String name, String path) {
        return baseCookie(name, "").path(path).maxAge(0).build();
    }

    private ResponseCookie.ResponseCookieBuilder baseCookie(String name, String value) {
        return ResponseCookie.from(name, value)
                .httpOnly(true)
                .secure(properties.getRefresh().isCookieSecure())
                .sameSite(properties.getRefresh().getCookieSameSite());
    }

    private static String readCookie(HttpServletRequest request, String name) {
        if (request.getCookies() == null) {
            return null;
        }
        for (Cookie cookie : request.getCookies()) {
            if (cookie.getName().equals(name)) {
                return cookie.getValue();
            }
        }
        return null;
    }

    private String randomState() {
        byte[] bytes = new byte[16];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    record TokenResponse(String accessToken, long expiresIn) {
    }
}
