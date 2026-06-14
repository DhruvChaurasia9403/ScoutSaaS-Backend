package com.veloraa.support.internal;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.List;

/** Binds {@code veloraa.support.*}. Where ticket alert emails are sent (defaults to the admin allowlist). */
@ConfigurationProperties(prefix = "veloraa.support")
public class SupportProperties {

    private List<String> alertEmails = new ArrayList<>();

    public List<String> getAlertEmails() {
        return alertEmails;
    }

    public void setAlertEmails(List<String> alertEmails) {
        this.alertEmails = alertEmails;
    }
}
