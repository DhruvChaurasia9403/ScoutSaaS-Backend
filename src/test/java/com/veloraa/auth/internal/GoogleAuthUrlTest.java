package com.veloraa.auth.internal;

import org.junit.jupiter.api.Test;

import java.net.URI;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

/**
 * Regression: the Google consent URL must be percent-encoded. The space-separated
 * {@code scope} once left raw spaces in the URL, so {@code URI.create()} in the
 * controller threw and the login start endpoint 500'd.
 */
class GoogleAuthUrlTest {

    @Test
    void authorizationUrlIsEncodedAndParseable() {
        AuthProperties props = new AuthProperties();
        props.getGoogle().setClientId("test-client-id");
        props.getGoogle().setRedirectUri("https://scoutsaas-api.onrender.com/api/v1/auth/google/callback");

        String url = new GoogleIdentityClientImpl(props).authorizationUrl("state-token-123");

        assertThat(url).doesNotContain(" ");
        assertThat(url).contains("scope=openid%20email%20profile");
        assertThatCode(() -> URI.create(url)).doesNotThrowAnyException();
    }
}
