package com.veloraa.inbox.internal;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Binds {@code veloraa.outreach.*}: how aggressively the shared lead pool may be
 * contacted across orgs, plus the salt used to hash globally-suppressed emails.
 */
@ConfigurationProperties(prefix = "veloraa.outreach")
public class ContactPolicyProperties {

    /** Min days before a DIFFERENT org may contact a lead the platform recently emailed. */
    private int cooldownDays = 21;
    /** Rolling window for the distinct-sender cap. */
    private int windowDays = 90;
    /** Max distinct orgs that may contact one lead within the window. */
    private int maxDistinctOrgs = 3;
    /** Salt for hashing globally-suppressed emails (override in prod). */
    private String emailHashSalt = "veloraa-dev-suppress-salt-change-me";

    public int getCooldownDays() {
        return cooldownDays;
    }

    public void setCooldownDays(int cooldownDays) {
        this.cooldownDays = cooldownDays;
    }

    public int getWindowDays() {
        return windowDays;
    }

    public void setWindowDays(int windowDays) {
        this.windowDays = windowDays;
    }

    public int getMaxDistinctOrgs() {
        return maxDistinctOrgs;
    }

    public void setMaxDistinctOrgs(int maxDistinctOrgs) {
        this.maxDistinctOrgs = maxDistinctOrgs;
    }

    public String getEmailHashSalt() {
        return emailHashSalt;
    }

    public void setEmailHashSalt(String emailHashSalt) {
        this.emailHashSalt = emailHashSalt;
    }
}
