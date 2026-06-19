package com.veloraa.inbox.web;

import com.veloraa.auth.api.AuthPrincipal;
import com.veloraa.inbox.api.GmailFacade;
import com.veloraa.inbox.api.GmailStatus;
import com.veloraa.inbox.internal.GmailProperties;
import com.veloraa.shared.error.AppException;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;

/**
 * Per-user Gmail connect flow. {@code /connect} is called by the SPA (authenticated)
 * and returns the consent URL; the browser is sent there; Google redirects back to
 * {@code /callback} (a top-level navigation, so it's public and the user is carried
 * in the signed state).
 *
 * <p>Security model: the {@code state} is an AES-encrypted, user-bound, 10-minute token
 * minted server-side and fully re-validated in {@code completeConnect}. It cannot be
 * forged or replayed for another user, so IT is the real CSRF guard. The state cookie
 * is defence-in-depth — enforced only when the browser actually returns it. That keeps
 * the flow working across sites (SPA and API on different domains) and in browsers that
 * block third-party cookies entirely (Safari/Firefox), where the cookie never arrives.
 */
@RestController
@RequestMapping("/api/v1/inbox/gmail")
class GmailController {

    private static final Logger log = LoggerFactory.getLogger(GmailController.class);

    private static final String STATE_COOKIE = "veloraa_gmail_state";
    private static final String COOKIE_PATH = "/api/v1/inbox/gmail";

    private final GmailFacade gmail;
    private final GmailProperties properties;

    GmailController(GmailFacade gmail, GmailProperties properties) {
        this.gmail = gmail;
        this.properties = properties;
    }

    @GetMapping("/connect")
    Map<String, String> connect(@AuthenticationPrincipal AuthPrincipal principal, HttpServletResponse response) {
        GmailFacade.ConnectStart start = gmail.beginConnect(principal.userId());
        response.addHeader(HttpHeaders.SET_COOKIE, stateCookie(start.state(), Duration.ofMinutes(10)).toString());
        return Map.of("url", start.url());
    }

    @GetMapping("/callback")
    ResponseEntity<Void> callback(@RequestParam(required = false) String code,
                                  @RequestParam(required = false) String state,
                                  @RequestParam(required = false) String error,
                                  @CookieValue(name = STATE_COOKIE, required = false) String cookieState) {
        try {
            if (error != null && !error.isBlank()) {
                // User declined consent (or Google returned an error) — no code is sent.
                throw AppException.validation("Gmail authorization was cancelled.");
            }
            if (code == null || code.isBlank() || state == null || state.isBlank()) {
                throw AppException.unauthenticated("Invalid or missing Gmail connect state.");
            }
            // Defence-in-depth: if the browser returned the cookie it must match; if it was dropped
            // (cross-site / third-party-cookie blocking) we still trust the unforgeable encrypted state.
            if (cookieState != null && !cookieState.equals(state)) {
                throw AppException.unauthenticated("Gmail connect state did not match. Please try again.");
            }
            gmail.completeConnect(state, code);
            return redirect(properties.getSuccessRedirect());
        } catch (AppException e) {
            // The callback is a top-level browser navigation, so a thrown error would render as raw
            // JSON in the address bar. Redirect back to the app with a friendly, encoded reason instead.
            log.info("Gmail connect failed: {}", e.getMessage());
            return redirect(errorRedirect(e.getMessage()));
        }
    }

    @GetMapping("/status")
    GmailStatus status(@AuthenticationPrincipal AuthPrincipal principal) {
        return gmail.status(principal.userId());
    }

    /** Build the state cookie with the configured cross-site attributes (None+Secure in prod). */
    private ResponseCookie stateCookie(String value, Duration maxAge) {
        return ResponseCookie.from(STATE_COOKIE, value)
                .httpOnly(true)
                .secure(properties.isCookieSecure())
                .sameSite(properties.getCookieSameSite())
                .path(COOKIE_PATH)
                .maxAge(maxAge)
                .build();
    }

    /** 302 to the SPA, clearing the state cookie (matching attributes so the delete sticks). */
    private ResponseEntity<Void> redirect(String location) {
        return ResponseEntity.status(HttpStatus.FOUND)
                .header(HttpHeaders.SET_COOKIE, stateCookie("", Duration.ZERO).toString())
                .location(URI.create(location))
                .build();
    }

    /** Derive a failure URL from the success redirect, carrying a short, safe reason for the SPA. */
    private String errorRedirect(String reason) {
        String success = properties.getSuccessRedirect();
        String base = success.contains("gmail=connected")
                ? success.replace("gmail=connected", "gmail=error")
                : success + (success.contains("?") ? "&" : "?") + "gmail=error";
        if (reason != null && !reason.isBlank()) {
            base = base + "&reason=" + URLEncoder.encode(reason, StandardCharsets.UTF_8);
        }
        return base;
    }
}
