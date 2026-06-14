package com.veloraa.auth.internal;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.veloraa.shared.error.AppException;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * Real Google OAuth client: builds the consent URL, exchanges the authorization
 * code for an access token, then fetches the userinfo. We use the freshly minted
 * access token against the userinfo endpoint (over TLS, straight from Google) so
 * we don't need to verify Google's id_token signature ourselves.
 */
@Component
class GoogleIdentityClientImpl implements GoogleIdentityClient {

    private static final String AUTH_URL = "https://accounts.google.com/o/oauth2/v2/auth";
    private static final String TOKEN_URL = "https://oauth2.googleapis.com/token";
    private static final String USERINFO_URL = "https://www.googleapis.com/oauth2/v3/userinfo";

    private final AuthProperties properties;
    private final RestClient http = RestClient.create();

    GoogleIdentityClientImpl(AuthProperties properties) {
        this.properties = properties;
    }

    @Override
    public String authorizationUrl(String state) {
        return UriComponentsBuilder.fromUriString(AUTH_URL)
                .queryParam("client_id", properties.getGoogle().getClientId())
                .queryParam("redirect_uri", properties.getGoogle().getRedirectUri())
                .queryParam("response_type", "code")
                .queryParam("scope", "openid email profile")
                .queryParam("state", state)
                .queryParam("access_type", "offline")
                .queryParam("include_granted_scopes", "true")
                .encode() // percent-encode values (the space-separated scope) so URI.create() accepts it
                .build()
                .toUriString();
    }

    @Override
    public GoogleUser exchangeCodeForUser(String code) {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("code", code);
        form.add("client_id", properties.getGoogle().getClientId());
        form.add("client_secret", properties.getGoogle().getClientSecret());
        form.add("redirect_uri", properties.getGoogle().getRedirectUri());
        form.add("grant_type", "authorization_code");

        TokenResponse token = http.post()
                .uri(TOKEN_URL)
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form)
                .retrieve()
                .body(TokenResponse.class);

        if (token == null || token.accessToken() == null) {
            throw AppException.upstream("Google token exchange failed.");
        }

        UserInfo info = http.get()
                .uri(USERINFO_URL)
                .header("Authorization", "Bearer " + token.accessToken())
                .retrieve()
                .body(UserInfo.class);

        if (info == null || info.sub() == null) {
            throw AppException.upstream("Could not read Google profile.");
        }
        String displayName = info.name() != null ? info.name() : info.email();
        return new GoogleUser(info.sub(), info.email(), displayName, info.picture());
    }

    private record TokenResponse(@JsonProperty("access_token") String accessToken,
                                 @JsonProperty("id_token") String idToken) {
    }

    private record UserInfo(String sub, String email, String name, String picture) {
    }
}
