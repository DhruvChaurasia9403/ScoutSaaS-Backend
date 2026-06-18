package com.veloraa.config;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

/**
 * Verifies Cloudflare Turnstile tokens server-side (bot / credential-stuffing protection on
 * the auth endpoints). Config-gated: with no secret set ({@code veloraa.turnstile.enabled=false},
 * the default) every check is a no-op, so local/dev and un-provisioned deploys behave exactly as
 * before. When enabled, a missing token or a genuine challenge failure is rejected; a transient
 * failure to REACH Cloudflare fails open (the rate limiter + per-account lockout still apply), so
 * a Cloudflare blip can't lock everyone out of login.
 */
@Service
public class TurnstileService {

    private static final Logger log = LoggerFactory.getLogger(TurnstileService.class);

    private final boolean enabled;
    private final String secret;
    private final String verifyUrl;
    private final ObjectMapper mapper;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    TurnstileService(@Value("${veloraa.turnstile.enabled:false}") boolean enabled,
                     @Value("${veloraa.turnstile.secret:}") String secret,
                     @Value("${veloraa.turnstile.verify-url:https://challenges.cloudflare.com/turnstile/v0/siteverify}") String verifyUrl,
                     ObjectMapper mapper) {
        this.enabled = enabled && secret != null && !secret.isBlank();
        this.secret = secret;
        this.verifyUrl = verifyUrl;
        this.mapper = mapper;
        if (this.enabled) {
            log.info("Turnstile bot protection is ENABLED on auth endpoints.");
        }
    }

    /** True if the challenge passed — or if Turnstile is not configured (no-op). */
    public boolean verify(String token, String remoteIp) {
        if (!enabled) {
            return true; // not configured — skip
        }
        if (token == null || token.isBlank()) {
            return false; // enabled but the client sent no token — reject
        }
        try {
            StringBuilder form = new StringBuilder()
                    .append("secret=").append(enc(secret))
                    .append("&response=").append(enc(token));
            if (remoteIp != null && !remoteIp.isBlank()) {
                form.append("&remoteip=").append(enc(remoteIp));
            }
            HttpRequest request = HttpRequest.newBuilder(URI.create(verifyUrl))
                    .timeout(Duration.ofSeconds(8))
                    .header("Content-Type", "application/x-www-form-urlencoded")
                    .POST(HttpRequest.BodyPublishers.ofString(form.toString()))
                    .build();
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            JsonNode json = mapper.readTree(response.body());
            return json.path("success").asBoolean(false); // a genuine "success:false" is rejected
        } catch (Exception e) {
            // Couldn't reach/parse Cloudflare — fail OPEN so an outage doesn't block all logins.
            log.warn("Turnstile siteverify call failed; allowing this request: {}", e.toString());
            return true;
        }
    }

    private static String enc(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
