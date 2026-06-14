package com.veloraa.inbox.internal;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.veloraa.shared.error.AppException;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.util.UriComponentsBuilder;

import java.time.Instant;

/**
 * The Gmail "connect your account" OAuth flow (separate from login). Requests the
 * gmail.send + gmail.readonly scopes with offline access so we get a refresh token,
 * then reads the account's email from userinfo. gmail.readonly lets the reply-sync
 * job re-open sent threads to detect replies; a user can decline it (send still
 * works) and {@code canRead} records what was actually granted.
 */
@Service
class GmailOAuthService {

    private static final String AUTH_URL = "https://accounts.google.com/o/oauth2/v2/auth";
    private static final String TOKEN_URL = "https://oauth2.googleapis.com/token";
    private static final String USERINFO_URL = "https://www.googleapis.com/oauth2/v3/userinfo";
    private static final String READ_SCOPE = "https://www.googleapis.com/auth/gmail.readonly";
    private static final String SCOPE =
            "openid email https://www.googleapis.com/auth/gmail.send " + READ_SCOPE;

    private final GmailProperties properties;
    private final ObjectMapper objectMapper;
    private final RestClient http = RestClient.create();

    GmailOAuthService(GmailProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    String authorizationUrl(String state) {
        return UriComponentsBuilder.fromUriString(AUTH_URL)
                .queryParam("client_id", properties.getClientId())
                .queryParam("redirect_uri", properties.getRedirectUri())
                .queryParam("response_type", "code")
                .queryParam("scope", SCOPE)
                .queryParam("state", state)
                .queryParam("access_type", "offline")
                .queryParam("prompt", "consent") // force a refresh token every time
                .encode() // percent-encode the space-separated scope so URI.create() accepts it
                .build()
                .toUriString();
    }

    ConnectedAccount exchangeCode(String code) {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("code", code);
        form.add("client_id", properties.getClientId());
        form.add("client_secret", properties.getClientSecret());
        form.add("redirect_uri", properties.getRedirectUri());
        form.add("grant_type", "authorization_code");

        try {
            JsonNode token = objectMapper.readTree(http.post().uri(TOKEN_URL)
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form).retrieve().body(String.class));
            String accessToken = token.path("access_token").asText(null);
            String refreshToken = token.path("refresh_token").asText(null);
            long expiresIn = token.path("expires_in").asLong(3600);
            if (accessToken == null || refreshToken == null) {
                throw AppException.upstream("Gmail did not return the expected tokens (try reconnecting).");
            }
            boolean canRead = token.path("scope").asText("").contains(READ_SCOPE);

            JsonNode info = objectMapper.readTree(http.get().uri(USERINFO_URL)
                    .header("Authorization", "Bearer " + accessToken)
                    .retrieve().body(String.class));
            String email = info.path("email").asText(null);
            if (email == null) {
                throw AppException.upstream("Could not read the connected Gmail address.");
            }
            return new ConnectedAccount(email, accessToken, refreshToken,
                    Instant.now().plusSeconds(expiresIn), canRead);
        } catch (RestClientException e) {
            throw AppException.upstream("Gmail connection failed: " + e.getMessage());
        } catch (AppException e) {
            throw e;
        } catch (Exception e) {
            throw AppException.upstream("Could not complete the Gmail connection.");
        }
    }

    record ConnectedAccount(String email, String accessToken, String refreshToken, Instant expiresAt,
                            boolean canRead) {
    }
}
