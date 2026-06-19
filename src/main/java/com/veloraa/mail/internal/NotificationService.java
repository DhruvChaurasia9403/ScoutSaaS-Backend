package com.veloraa.mail.internal;

import com.veloraa.mail.api.NotificationFacade;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Builds branded platform emails and hands them to the {@link PlatformMailer}. Owns
 * the (simple, inline) HTML templates and the verification/reset link format. Every
 * method is wrapped so a templating/transport problem is logged, never propagated.
 */
@Service
class NotificationService implements NotificationFacade {

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);
    private static final String BRAND = "ScoutSaaS";

    private final PlatformMailer mailer;
    private final MailProperties properties;

    NotificationService(PlatformMailer mailer, MailProperties properties) {
        this.mailer = mailer;
        this.properties = properties;
    }

    @Override
    public void sendWelcome(String toEmail, String toName) {
        safeSend(toEmail, toName, "Welcome to " + BRAND, () -> page(
                "Welcome aboard" + greetingSuffix(toName),
                "<p>Your " + BRAND + " workspace is ready. We've added <strong>starter credits</strong> "
                        + "to your account so you can run your first lead search right away.</p>"
                        + "<p>Pick a city and your niches, run the engine, and reach out — all in one place.</p>"
                        + button(properties.getAppBaseUrl(), "Open " + BRAND)));
    }

    @Override
    public void sendEmailVerification(String toEmail, String toName, String rawToken) {
        String link = link("/verify-email", rawToken);
        safeSend(toEmail, toName, "Confirm your email for " + BRAND, () -> page(
                "Confirm your email" + greetingSuffix(toName),
                "<p>Tap the button below to verify your email and activate your " + BRAND + " account. "
                        + "This link expires in 24 hours.</p>"
                        + button(link, "Verify email")
                        + fallbackLink(link)
                        + "<p style=\"color:#94a3b8;font-size:13px\">If you didn't create an account, you can ignore this email.</p>"));
    }

    @Override
    public void sendPasswordReset(String toEmail, String toName, String rawToken) {
        String link = link("/reset-password", rawToken);
        safeSend(toEmail, toName, "Reset your " + BRAND + " password", () -> page(
                "Reset your password" + greetingSuffix(toName),
                "<p>We received a request to set a new password. Tap the button below to choose one. "
                        + "This link expires in 1 hour and can be used once.</p>"
                        + button(link, "Set a new password")
                        + fallbackLink(link)
                        + "<p style=\"color:#94a3b8;font-size:13px\">If you didn't request this, you can safely ignore "
                        + "this email — your password won't change.</p>"));
    }

    @Override
    public void sendCreditsGranted(String toEmail, String toName, int amount, String reason) {
        safeSend(toEmail, toName, "You've received " + amount + " credits", () -> page(
                "You've received credits" + greetingSuffix(toName),
                "<p><strong>" + amount + " credits</strong> have been added to your " + BRAND + " account"
                        + (reason == null || reason.isBlank() ? "" : " (" + escape(reason) + ")") + ".</p>"
                        + "<p>They're ready to use on your next lead search.</p>"
                        + button(properties.getAppBaseUrl(), "Go to " + BRAND)));
    }

    @Override
    public void sendPaymentReceipt(String toEmail, String toName, Receipt receipt) {
        safeSend(toEmail, toName, BRAND + " receipt — " + receipt.credits() + " credits", () -> page(
                "Payment received" + greetingSuffix(toName),
                "<p>Thanks for your purchase. Here's your receipt:</p>"
                        + "<table style=\"border-collapse:collapse;font-size:14px;margin:16px 0\">"
                        + row("Pack", escape(receipt.packCode()))
                        + row("Credits", String.valueOf(receipt.credits()))
                        + row("Amount", formatAmount(receipt.amountMinor(), receipt.currency()))
                        + row("Payment ID", escape(receipt.paymentId()))
                        + "</table>"
                        + button(properties.getAppBaseUrl(), "View your account")));
    }

    @Override
    public void sendTicketRaised(List<String> toEmails, String fromEmail, String subject,
                                 String description, String pageUrl) {
        if (toEmails == null) {
            return;
        }
        String body = page(
                "New support ticket",
                "<p>A user reported an issue.</p>"
                        + "<table style=\"border-collapse:collapse;font-size:14px;margin:16px 0\">"
                        + row("From", escape(fromEmail))
                        + row("Subject", escape(subject))
                        + (pageUrl == null || pageUrl.isBlank() ? "" : row("Page", escape(pageUrl)))
                        + "</table>"
                        + "<div style=\"white-space:pre-wrap;background:#0b1020;border:1px solid #232a4d;"
                        + "border-radius:10px;padding:14px;color:#c7cbe6;font-size:14px\">" + escape(description) + "</div>");
        for (String to : toEmails) {
            safeSend(to, null, "[Ticket] " + truncate(subject), () -> body);
        }
    }

    @Override
    public void sendBulkComplete(String toEmail, String toName, int sent, int skipped, int failed) {
        safeSend(toEmail, toName, "Your auto-send finished — " + sent + " emails sent", () -> page(
                "Auto-send complete" + greetingSuffix(toName),
                "<p>Your bulk outreach run has finished.</p>"
                        + "<table style=\"border-collapse:collapse;font-size:14px;margin:16px 0\">"
                        + row("Sent", String.valueOf(sent))
                        + row("Skipped", String.valueOf(skipped))
                        + row("Failed", String.valueOf(failed))
                        + "</table>"
                        + "<p>Replies land straight in your inbox.</p>"
                        + button(properties.getAppBaseUrl() + "/inbox", "View your inbox")));
    }

    @Override
    public void sendRenewalReminder(String toEmail, String toName, String planName, int daysLeft,
                                    String renewsOn, int creditsLeft) {
        String days = daysLeft <= 1 ? "tomorrow" : "in " + daysLeft + " days";
        safeSend(toEmail, toName, "Your " + BRAND + " credits renew " + days, () -> page(
                "Your plan renews " + days + greetingSuffix(toName),
                "<p>Your <strong>" + escape(planName) + "</strong> plan renews on <strong>" + escape(renewsOn)
                        + "</strong>, when your monthly credit allowance resets.</p>"
                        + "<p>You still have <strong>" + creditsLeft + " credits</strong> this cycle — unused credits "
                        + "don't roll over, so it's a good time to run a few more searches or send outreach.</p>"
                        + button(properties.getAppBaseUrl(), "Use your credits")));
    }

    @Override
    public void sendBroadcast(String toEmail, String toName, String subject, String message) {
        String safeSubject = (subject == null || subject.isBlank()) ? "A note from " + BRAND : subject;
        safeSend(toEmail, toName, safeSubject, () -> page(
                escape(safeSubject) + greetingSuffix(toName),
                "<div style=\"white-space:pre-wrap;font-size:15px;line-height:1.6;color:#c7cbe6\">"
                        + escape(message) + "</div>"
                        + button(properties.getAppBaseUrl(), "Open " + BRAND)));
    }

    @Override
    public void sendTeamInvite(String toEmail, String inviterName, String orgName, String rawToken) {
        String link = link("/accept-invite", rawToken);
        String who = (inviterName == null || inviterName.isBlank()) ? "A teammate" : escape(firstName(inviterName));
        safeSend(toEmail, null, "You've been invited to " + escape(orgName) + " on " + BRAND, () -> page(
                "You're invited to join " + escape(orgName),
                "<p>" + who + " invited you to collaborate in <strong>" + escape(orgName) + "</strong> on " + BRAND
                        + ".</p><p>Accept the invite to join the workspace — sign in (or create your account with this "
                        + "email) and you'll be added automatically. This invite expires in 7 days.</p>"
                        + button(link, "Accept invitation")
                        + fallbackLink(link)));
    }

    @Override
    public void sendReferralReward(String toEmail, String toName, int credits) {
        safeSend(toEmail, toName, "You earned " + credits + " referral credits", () -> page(
                "Thanks for sharing" + greetingSuffix(toName),
                "<p>Someone you invited just joined " + BRAND + ", so we've added <strong>" + credits
                        + " credits</strong> to your account. Keep sharing to earn more.</p>"
                        + button(properties.getAppBaseUrl(), "Open " + BRAND)));
    }

    // ---- internals ------------------------------------------------------------

    private static String truncate(String value) {
        if (value == null) {
            return "";
        }
        return value.length() <= 80 ? value : value.substring(0, 77) + "...";
    }

    private interface Body {
        String render();
    }

    private void safeSend(String toEmail, String toName, String subject, Body body) {
        try {
            mailer.send(toEmail, toName, subject, body.render());
        } catch (Exception e) {
            log.warn("Notification \"{}\" to {} failed to build/send: {}", subject, toEmail, e.toString());
        }
    }

    private String link(String path, String rawToken) {
        return properties.getAppBaseUrl() + path + "?token="
                + URLEncoder.encode(rawToken == null ? "" : rawToken, StandardCharsets.UTF_8);
    }

    private static String greetingSuffix(String name) {
        return (name == null || name.isBlank()) ? "" : ", " + escape(firstName(name));
    }

    private static String firstName(String name) {
        String trimmed = name.trim();
        int space = trimmed.indexOf(' ');
        return space > 0 ? trimmed.substring(0, space) : trimmed;
    }

    private static String page(String heading, String inner) {
        // Branded shell every platform email shares: a gradient banner header + a dark card body.
        // Admins/operators only supply the subject + message; the polished UI is added here.
        return "<div style=\"background:#0b1020;padding:32px 16px;"
                + "font-family:'Segoe UI',Roboto,Helvetica,Arial,sans-serif\">"
                + "<div style=\"max-width:540px;margin:0 auto;border-radius:16px;overflow:hidden;"
                + "border:1px solid #232a4d;box-shadow:0 18px 50px rgba(0,0,0,0.35)\">"
                // ── Banner ──
                + "<div style=\"background:linear-gradient(135deg,#6366f1,#22d3ee);padding:22px 28px\">"
                + "<div style=\"font-size:19px;font-weight:800;letter-spacing:-0.3px;color:#ffffff\">" + BRAND + "</div>"
                + "<div style=\"font-size:11px;letter-spacing:0.18em;text-transform:uppercase;"
                + "color:rgba(255,255,255,0.85);margin-top:3px\">B2B Lead Engine</div>"
                + "</div>"
                // ── Body ──
                + "<div style=\"background:#10162e;padding:28px;color:#e9edfb\">"
                + "<h1 style=\"font-size:21px;margin:0 0 12px\">" + heading + "</h1>"
                + "<div style=\"font-size:15px;line-height:1.6;color:#c7cbe6\">" + inner + "</div>"
                + "<hr style=\"border:none;border-top:1px solid #232a4d;margin:26px 0 14px\">"
                + "<div style=\"font-size:12px;color:#6b7299\">Sent by " + BRAND + " · the B2B Lead Engine</div>"
                + "</div></div></div>";
    }

    private static String button(String href, String label) {
        return "<p style=\"margin:24px 0\"><a href=\"" + escape(href) + "\" "
                + "style=\"display:inline-block;background:#6366f1;color:#fff;text-decoration:none;"
                + "padding:12px 22px;border-radius:999px;font-weight:600;font-size:14px\">" + escape(label) + "</a></p>";
    }

    private static String fallbackLink(String href) {
        return "<p style=\"font-size:12px;color:#6b7299;word-break:break-all\">Or paste this link into your browser:<br>"
                + escape(href) + "</p>";
    }

    private static String row(String label, String value) {
        return "<tr><td style=\"padding:4px 24px 4px 0;color:#8b90b5\">" + label + "</td>"
                + "<td style=\"padding:4px 0;color:#e9edfb\">" + value + "</td></tr>";
    }

    private static String formatAmount(long amountMinor, String currency) {
        String major = String.format("%.2f", amountMinor / 100.0);
        return (currency == null || currency.isBlank() ? "" : escape(currency) + " ") + major;
    }

    /** Minimal HTML-escaping for the few dynamic values we interpolate into templates. */
    private static String escape(String value) {
        if (value == null) {
            return "";
        }
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }
}
