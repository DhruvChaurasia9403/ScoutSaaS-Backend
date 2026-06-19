package com.veloraa.inbox.internal;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Binds {@code veloraa.inbox.gmail.*} (reuses the Google OAuth client, Gmail send scope). */
@ConfigurationProperties(prefix = "veloraa.inbox.gmail")
public class GmailProperties {

    private String clientId;
    private String clientSecret;
    private String redirectUri = "http://localhost:8081/api/v1/inbox/gmail/callback";
    private String successRedirect = "http://localhost:5173/?gmail=connected";
    private int sendDailyLimit = 50;
    private String optOutFooter = "Not relevant? Reply \"unsubscribe\" and I won't email again.";
    // The short-lived OAuth `state` cookie must survive the cross-site connect flow (SPA origin ->
    // API origin). Defaults mirror the refresh cookie (REFRESH_COOKIE_*): set same-site=None +
    // secure=true when the SPA and API are on different domains.
    private boolean cookieSecure = false;
    private String cookieSameSite = "Lax";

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

    public String getSuccessRedirect() {
        return successRedirect;
    }

    public void setSuccessRedirect(String successRedirect) {
        this.successRedirect = successRedirect;
    }

    public int getSendDailyLimit() {
        return sendDailyLimit;
    }

    public void setSendDailyLimit(int sendDailyLimit) {
        this.sendDailyLimit = sendDailyLimit;
    }

    public String getOptOutFooter() {
        return optOutFooter;
    }

    public void setOptOutFooter(String optOutFooter) {
        this.optOutFooter = optOutFooter;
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
