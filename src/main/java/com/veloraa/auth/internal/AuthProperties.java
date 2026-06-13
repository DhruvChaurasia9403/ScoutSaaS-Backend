package com.veloraa.auth.internal;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * Binds {@code veloraa.auth.*} from configuration (and local secrets / env vars).
 */
@ConfigurationProperties(prefix = "veloraa.auth")
public class AuthProperties {

    private Jwt jwt = new Jwt();
    private Refresh refresh = new Refresh();
    private Google google = new Google();
    private String frontendRedirect = "http://localhost:5173/auth/callback";
    private int signupBonusCredits = 20;
    private Duration signupBonusTtl = Duration.ofDays(30);
    /** Emails promoted to platform ADMIN on sign-in (the operator/founder accounts). */
    private List<String> adminEmails = new ArrayList<>();

    public List<String> getAdminEmails() {
        return adminEmails;
    }

    public void setAdminEmails(List<String> adminEmails) {
        this.adminEmails = adminEmails;
    }

    public Jwt getJwt() {
        return jwt;
    }

    public void setJwt(Jwt jwt) {
        this.jwt = jwt;
    }

    public Refresh getRefresh() {
        return refresh;
    }

    public void setRefresh(Refresh refresh) {
        this.refresh = refresh;
    }

    public Google getGoogle() {
        return google;
    }

    public void setGoogle(Google google) {
        this.google = google;
    }

    public String getFrontendRedirect() {
        return frontendRedirect;
    }

    public void setFrontendRedirect(String frontendRedirect) {
        this.frontendRedirect = frontendRedirect;
    }

    public int getSignupBonusCredits() {
        return signupBonusCredits;
    }

    public void setSignupBonusCredits(int signupBonusCredits) {
        this.signupBonusCredits = signupBonusCredits;
    }

    public Duration getSignupBonusTtl() {
        return signupBonusTtl;
    }

    public void setSignupBonusTtl(Duration signupBonusTtl) {
        this.signupBonusTtl = signupBonusTtl;
    }

    public static class Jwt {
        private String secret;
        private Duration accessTtl = Duration.ofMinutes(15);

        public String getSecret() {
            return secret;
        }

        public void setSecret(String secret) {
            this.secret = secret;
        }

        public Duration getAccessTtl() {
            return accessTtl;
        }

        public void setAccessTtl(Duration accessTtl) {
            this.accessTtl = accessTtl;
        }
    }

    public static class Refresh {
        private Duration ttl = Duration.ofDays(30);
        private String cookieName = "veloraa_rt";
        private boolean cookieSecure = false;
        private String cookieSameSite = "Lax";

        public Duration getTtl() {
            return ttl;
        }

        public void setTtl(Duration ttl) {
            this.ttl = ttl;
        }

        public String getCookieName() {
            return cookieName;
        }

        public void setCookieName(String cookieName) {
            this.cookieName = cookieName;
        }

        public boolean isCookieSecure() {
            return cookieSecure;
        }

        public void setCookieSecure(boolean cookieSecure) {
            this.cookieSecure = cookieSecure;
        }

        public String getCookieSameSite() {
            return cookieSameSite;
        }

        public void setCookieSameSite(String cookieSameSite) {
            this.cookieSameSite = cookieSameSite;
        }
    }

    public static class Google {
        private String clientId;
        private String clientSecret;
        private String redirectUri = "http://localhost:8081/api/v1/auth/google/callback";

        public String getClientId() {
            return clientId;
        }

        public void setClientId(String clientId) {
            this.clientId = clientId;
        }

        public String getClientSecret() {
            return clientSecret;
        }

        public void setClientSecret(String clientSecret) {
            this.clientSecret = clientSecret;
        }

        public String getRedirectUri() {
            return redirectUri;
        }

        public void setRedirectUri(String redirectUri) {
            this.redirectUri = redirectUri;
        }
    }
}
