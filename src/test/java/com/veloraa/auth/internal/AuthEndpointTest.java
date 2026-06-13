package com.veloraa.auth.internal;

import com.jayway.jsonpath.JsonPath;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Exercises the auth endpoints and the security filter chain end-to-end through
 * MockMvc, with the Google client stubbed so no real network call happens.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class AuthEndpointTest {

    @Autowired
    private MockMvc mvc;
    @Autowired
    private AuthProperties properties;
    @Autowired
    private JdbcTemplate jdbc;

    @MockitoBean
    private GoogleIdentityClient googleClient;

    @BeforeEach
    void reset() {
        jdbc.execute("TRUNCATE TABLE users CASCADE");
    }

    @Test
    void meRequiresAuthentication() throws Exception {
        mvc.perform(get("/api/v1/auth/me")).andExpect(status().isUnauthorized());
    }

    @Test
    void fullGoogleLoginLoop() throws Exception {
        when(googleClient.authorizationUrl(anyString()))
                .thenReturn("https://accounts.google.com/o/oauth2/v2/auth?test=1");
        when(googleClient.exchangeCodeForUser("code-xyz"))
                .thenReturn(new GoogleUser("sub-ep", "ep@test.dev", "EP User", "pic"));

        // 1) start login -> 302 to Google + state cookie
        MvcResult start = mvc.perform(get("/api/v1/auth/google"))
                .andExpect(status().isFound())
                .andReturn();
        Cookie stateCookie = start.getResponse().getCookie("veloraa_oauth_state");
        assertThat(stateCookie).isNotNull();

        // 2) callback -> sets refresh cookie + redirects to the SPA
        MvcResult callback = mvc.perform(get("/api/v1/auth/google/callback")
                        .param("code", "code-xyz")
                        .param("state", stateCookie.getValue())
                        .cookie(stateCookie))
                .andExpect(status().isFound())
                .andExpect(header().string("Location", properties.getFrontendRedirect()))
                .andReturn();
        Cookie refreshCookie = callback.getResponse().getCookie(properties.getRefresh().getCookieName());
        assertThat(refreshCookie).isNotNull();

        // 3) exchange the refresh cookie for an in-memory access token
        MvcResult refreshed = mvc.perform(post("/api/v1/auth/token/refresh").cookie(refreshCookie))
                .andExpect(status().isOk())
                .andReturn();
        String accessToken = JsonPath.read(refreshed.getResponse().getContentAsString(), "$.accessToken");
        assertThat(accessToken).isNotBlank();

        // 4) the access token unlocks the protected endpoint
        mvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("ep@test.dev"))
                .andExpect(jsonPath("$.organizations.length()").value(1));
    }
}
