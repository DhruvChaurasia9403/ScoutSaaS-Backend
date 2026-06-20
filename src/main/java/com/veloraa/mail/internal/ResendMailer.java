package com.veloraa.mail.internal;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;

/**
 * Sends platform email via the Resend HTTPS API (https://resend.com/docs).
 * Best-effort: any failure is logged and swallowed. If no API key is configured the
 * email is logged instead of sent — so dev/test work with zero setup and a
 * misconfigured prod degrades to "no email" rather than crashing a user flow.
 */
@Component
class ResendMailer implements PlatformMailer {

    private static final Logger log = LoggerFactory.getLogger(ResendMailer.class);

    private final MailProperties properties;
    private final ObjectMapper objectMapper;
    private final MailControlService mailControl;
    private final HttpClient client = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build();

    ResendMailer(MailProperties properties, ObjectMapper objectMapper, MailControlService mailControl) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.mailControl = mailControl;
    }

    /** Surface the most common misconfiguration at boot instead of letting it fail silently per-email. */
    @PostConstruct
    void warnIfMisconfigured() {
        boolean hasKey = properties.getApiKey() != null && !properties.getApiKey().isBlank();
        String from = properties.getFromEmail() == null ? "" : properties.getFromEmail();
        if (hasKey && from.endsWith("@resend.dev")) {
            log.warn("Platform mail uses the Resend sandbox sender ({}). Resend will ONLY deliver to your own "
                    + "Resend account email — verification/welcome/reset emails to other users are REJECTED. "
                    + "Verify a domain at resend.com/domains and set MAIL_FROM_EMAIL to an address on it.", from);
        }
    }

    @Override
    public boolean send(String toEmail, String toName, String subject, String html) {
        if (toEmail == null || toEmail.isBlank()) {
            return false;
        }
        if (mailControl.emailsPaused()) {
            log.info("Outbound platform email is PAUSED (operator kill-switch); skipping \"{}\" to {}", subject, toEmail);
            return false;
        }
        if (properties.getApiKey() == null || properties.getApiKey().isBlank()) {
            log.warn("Platform mail not configured (veloraa.mail.api-key blank); would send to {} subject \"{}\"",
                    toEmail, subject);
            return false;
        }
        try {
            Map<String, Object> payload = Map.of(
                    "from", from(),
                    "to", List.of(recipient(toEmail, toName)),
                    "subject", subject,
                    "html", html);
            HttpRequest request = HttpRequest.newBuilder(URI.create(properties.getBaseUrl() + "/emails"))
                    .timeout(Duration.ofSeconds(10))
                    .header("Authorization", "Bearer " + properties.getApiKey())
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(payload)))
                    .build();
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() >= 200 && response.statusCode() < 300) {
                return true;
            }
            if (response.statusCode() == 403) {
                log.error("Resend REJECTED email to {} (403). Your sending domain isn't verified, so Resend only "
                        + "allows your own account email. Verify a domain at resend.com/domains and set "
                        + "MAIL_FROM_EMAIL to an address on it. Provider said: {}", toEmail, response.body());
            } else {
                log.warn("Resend rejected email to {} (status {}): {}", toEmail, response.statusCode(), response.body());
            }
            return false;
        } catch (Exception e) {
            log.warn("Failed to send platform email to {}: {}", toEmail, e.toString());
            return false;
        }
    }

    private String from() {
        String name = properties.getFromName();
        return (name == null || name.isBlank())
                ? properties.getFromEmail()
                : name + " <" + properties.getFromEmail() + ">";
    }

    private static String recipient(String email, String name) {
        return (name == null || name.isBlank()) ? email : name + " <" + email + ">";
    }
}
