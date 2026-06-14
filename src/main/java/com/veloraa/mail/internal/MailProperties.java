package com.veloraa.mail.internal;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Binds {@code veloraa.mail.*} — the PLATFORM transactional email sender (welcome,
 * verification, password reset, credit-grant, receipts). This is the company sender
 * and is entirely separate from the per-user Gmail outreach (the {@code inbox} module).
 *
 * <p>Default provider is Resend (a simple HTTPS API). If {@code apiKey} is blank the
 * mailer logs instead of sending, so local/dev/test never need a real key and the app
 * still boots. NOTE: Resend can only send from a DOMAIN you have verified — set
 * {@code fromEmail} to an address on that domain (the onboarding sandbox is
 * {@code onboarding@resend.dev}); it cannot send as an @gmail.com address.
 */
@ConfigurationProperties(prefix = "veloraa.mail")
public class MailProperties {

    /** Resend API key. Blank => mailer logs instead of sending (dev/test safe). */
    private String apiKey = "";
    /** Verified sender address. Must be on a domain verified with the provider. */
    private String fromEmail = "onboarding@resend.dev";
    private String fromName = "ScoutSaaS";
    /** Provider HTTPS base URL (Resend by default). */
    private String baseUrl = "https://api.resend.com";
    /** Public SPA base URL, used to build verification / reset links. */
    private String appBaseUrl = "http://localhost:5173";

    public String getApiKey() {
        return apiKey;
    }

    public void setApiKey(String apiKey) {
        this.apiKey = apiKey;
    }

    public String getFromEmail() {
        return fromEmail;
    }

    public void setFromEmail(String fromEmail) {
        this.fromEmail = fromEmail;
    }

    public String getFromName() {
        return fromName;
    }

    public void setFromName(String fromName) {
        this.fromName = fromName;
    }

    public String getBaseUrl() {
        return baseUrl;
    }

    public void setBaseUrl(String baseUrl) {
        this.baseUrl = baseUrl;
    }

    public String getAppBaseUrl() {
        return appBaseUrl;
    }

    public void setAppBaseUrl(String appBaseUrl) {
        this.appBaseUrl = appBaseUrl;
    }
}
