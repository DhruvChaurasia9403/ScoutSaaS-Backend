package com.veloraa.auth.web;

import com.veloraa.auth.api.AuthPrincipal;
import com.veloraa.auth.internal.AuthProperties;
import com.veloraa.auth.internal.AuthService;
import com.veloraa.auth.internal.PasswordAuthService;
import com.veloraa.auth.internal.UserGeoService;
import com.veloraa.shared.error.AppException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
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
    private final PasswordAuthService passwordAuth;
    private final UserGeoService userGeo;
    private final AuthProperties properties;
    private final com.veloraa.config.ClientIpResolver clientIpResolver;
    private final SecureRandom random = new SecureRandom();

    AuthController(AuthService authService, PasswordAuthService passwordAuth, UserGeoService userGeo,
                   AuthProperties properties, com.veloraa.config.ClientIpResolver clientIpResolver) {
        this.authService = authService;
        this.passwordAuth = passwordAuth;
        this.userGeo = userGeo;
        this.properties = properties;
        this.clientIpResolver = clientIpResolver;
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
    AuthService.MeView me(@AuthenticationPrincipal AuthPrincipal principal, HttpServletRequest request) {
        // Best-effort, off-thread, throttled, opt-in (veloraa.geoip.enabled): record approx. location.
        userGeo.recordLoginLocation(principal.userId(), clientIpResolver.resolve(request));
        return authService.me(principal.userId());
    }

    @PatchMapping("/me")
    AuthService.MeView updateProfile(@AuthenticationPrincipal AuthPrincipal principal,
                                     @Valid @RequestBody UpdateProfileRequest body) {
        return authService.updateProfile(principal.userId(), body.name());
    }

    /** GDPR/DPDP "download my data". */
    @GetMapping("/me/export")
    AuthService.AccountExport exportData(@AuthenticationPrincipal AuthPrincipal principal) {
        return authService.exportData(principal.userId());
    }

    /** Delete (soft-delete + anonymize) the account and clear the session. */
    @DeleteMapping("/me")
    ResponseEntity<Void> deleteAccount(@AuthenticationPrincipal AuthPrincipal principal,
                                       @RequestBody(required = false) DeleteAccountRequest body) {
        passwordAuth.deleteAccount(principal.userId(), body == null ? null : body.password());
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE,
                        expireCookie(properties.getRefresh().getCookieName(), STATE_COOKIE_PATH).toString())
                .build();
    }

    // ---- email + password -----------------------------------------------------

    private static final MessageResponse GENERIC =
            new MessageResponse("If that email can be used, we've sent a message with the next steps.");

    @PostMapping("/register")
    ResponseEntity<MessageResponse> register(@Valid @RequestBody RegisterRequest body, HttpServletRequest request) {
        rejectIfBot(body.website());
        passwordAuth.register(body.email(), body.name(), body.password());
        return ResponseEntity.accepted().body(GENERIC); // generic: never reveal whether the email existed
    }

    @PostMapping("/verify-email")
    ResponseEntity<TokenResponse> verifyEmail(@Valid @RequestBody TokenBody body) {
        return withSession(passwordAuth.verifyEmail(body.token()));
    }

    @PostMapping("/resend-verification")
    ResponseEntity<MessageResponse> resendVerification(@Valid @RequestBody EmailBody body) {
        passwordAuth.resendVerification(body.email());
        return ResponseEntity.accepted().body(GENERIC);
    }

    @PostMapping("/login")
    ResponseEntity<TokenResponse> login(@Valid @RequestBody LoginRequest body, HttpServletRequest request) {
        rejectIfBot(body.website());
        return withSession(passwordAuth.login(body.email(), body.password()));
    }

    @PostMapping("/forgot-password")
    ResponseEntity<MessageResponse> forgotPassword(@Valid @RequestBody EmailBody body) {
        passwordAuth.requestPasswordReset(body.email());
        return ResponseEntity.accepted().body(GENERIC);
    }

    @PostMapping("/reset-password")
    ResponseEntity<TokenResponse> resetPassword(@Valid @RequestBody ResetRequest body) {
        return withSession(passwordAuth.resetPassword(body.token(), body.password()));
    }

    @PostMapping("/change-password")
    ResponseEntity<TokenResponse> changePassword(@AuthenticationPrincipal AuthPrincipal principal,
                                                 @Valid @RequestBody ChangePasswordRequest body) {
        return withSession(passwordAuth.changePassword(principal.userId(), body.oldPassword(), body.newPassword()));
    }

    // ---- helpers --------------------------------------------------------------

    /**
     * Honeypot bot guard: {@code website} is a hidden field no human ever sees or fills. If it carries
     * any value the submission is an automated form-filler, so we reject it. Real abuse protection on
     * these endpoints comes from the per-IP rate limiter + required email verification; this just swats
     * the dumb bots that Turnstile used to (without a third-party challenge that can break or annoy users).
     */
    private void rejectIfBot(String honeypot) {
        if (honeypot != null && !honeypot.isBlank()) {
            throw AppException.validation("Request rejected.");
        }
    }

    /** Set the rotated refresh cookie and return the access token (used by all auto-login endpoints). */
    private ResponseEntity<TokenResponse> withSession(AuthService.TokenPair tokens) {
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, refreshCookie(tokens.refreshToken(), tokens.refreshExpiresAt()).toString())
                .body(new TokenResponse(tokens.accessToken(), tokens.accessExpiresInSeconds()));
    }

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

    record MessageResponse(String message) {
    }

    // `website` is the honeypot field (hidden in the UI; only bots fill it).
    record RegisterRequest(@NotBlank @Email String email, @NotBlank String name, @NotBlank String password,
                           String website) {
    }

    record LoginRequest(@NotBlank String email, @NotBlank String password, String website) {
    }

    record EmailBody(@NotBlank @Email String email) {
    }

    record TokenBody(@NotBlank String token) {
    }

    record ResetRequest(@NotBlank String token, @NotBlank String password) {
    }

    record ChangePasswordRequest(String oldPassword, @NotBlank String newPassword) {
    }

    record UpdateProfileRequest(@NotBlank String name) {
    }

    record DeleteAccountRequest(String password) {
    }
}
