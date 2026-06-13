package com.veloraa.inbox.web;

import com.veloraa.auth.api.AuthPrincipal;
import com.veloraa.inbox.api.GmailFacade;
import com.veloraa.inbox.api.GmailStatus;
import com.veloraa.inbox.internal.GmailProperties;
import com.veloraa.shared.error.AppException;
import jakarta.servlet.http.HttpServletResponse;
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
import java.time.Duration;
import java.util.Map;

/**
 * Per-user Gmail connect flow. {@code /connect} is called by the SPA (authenticated)
 * and returns the consent URL; the browser is sent there; Google redirects back to
 * {@code /callback} (a top-level navigation, so it's public and the user is carried
 * in the signed state).
 */
@RestController
@RequestMapping("/api/v1/inbox/gmail")
class GmailController {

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
        ResponseCookie cookie = ResponseCookie.from(STATE_COOKIE, start.state())
                .httpOnly(true).secure(false).sameSite("Lax").path(COOKIE_PATH)
                .maxAge(Duration.ofMinutes(10)).build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
        return Map.of("url", start.url());
    }

    @GetMapping("/callback")
    ResponseEntity<Void> callback(@RequestParam String code,
                                  @RequestParam(required = false) String state,
                                  @CookieValue(name = STATE_COOKIE, required = false) String cookieState,
                                  HttpServletResponse response) {
        if (cookieState == null || !cookieState.equals(state)) {
            throw AppException.unauthenticated("Invalid or missing Gmail connect state.");
        }
        gmail.completeConnect(state, code);
        ResponseCookie cleared = ResponseCookie.from(STATE_COOKIE, "").path(COOKIE_PATH).maxAge(0).build();
        return ResponseEntity.status(HttpStatus.FOUND)
                .header(HttpHeaders.SET_COOKIE, cleared.toString())
                .location(URI.create(properties.getSuccessRedirect()))
                .build();
    }

    @GetMapping("/status")
    GmailStatus status(@AuthenticationPrincipal AuthPrincipal principal) {
        return gmail.status(principal.userId());
    }
}
