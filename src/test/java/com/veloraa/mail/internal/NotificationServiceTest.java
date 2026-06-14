package com.veloraa.mail.internal;

import com.veloraa.mail.api.NotificationFacade;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

/**
 * Context-free coverage of the platform email templates: the verification and reset
 * links are built from the app base URL with the raw token, subjects are sensible,
 * and a null recipient name never breaks template rendering.
 */
class NotificationServiceTest {

    private final PlatformMailer mailer = mock(PlatformMailer.class);

    private NotificationService service() {
        MailProperties props = new MailProperties();
        props.setAppBaseUrl("https://app.example.com");
        return new NotificationService(mailer, props);
    }

    @Test
    void verificationEmailContainsLinkAndSubject() {
        service().sendEmailVerification("user@example.com", "Alice", "TOK123");

        ArgumentCaptor<String> subject = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> html = ArgumentCaptor.forClass(String.class);
        verify(mailer).send(eq("user@example.com"), eq("Alice"), subject.capture(), html.capture());

        assertTrue(html.getValue().contains("https://app.example.com/verify-email?token=TOK123"),
                "verification link should be in the body");
        assertTrue(subject.getValue().toLowerCase().contains("confirm"), "subject should mention confirming");
    }

    @Test
    void resetEmailContainsResetLink() {
        service().sendPasswordReset("user@example.com", "Bob", "RESET999");

        ArgumentCaptor<String> html = ArgumentCaptor.forClass(String.class);
        verify(mailer).send(eq("user@example.com"), eq("Bob"), any(), html.capture());

        assertTrue(html.getValue().contains("https://app.example.com/reset-password?token=RESET999"),
                "reset link should be in the body");
    }

    @Test
    void receiptEmailRendersAmountAndCredits() {
        service().sendPaymentReceipt("buyer@example.com", "Cara",
                new NotificationFacade.Receipt("PRO_600", 600, 249900L, "INR", "pay_abc123"));

        ArgumentCaptor<String> html = ArgumentCaptor.forClass(String.class);
        verify(mailer).send(eq("buyer@example.com"), eq("Cara"), any(), html.capture());

        String body = html.getValue();
        assertTrue(body.contains("600"), "credits should appear");
        assertTrue(body.contains("2499.00") && body.contains("INR"), "formatted amount should appear");
    }

    @Test
    void nullRecipientNameDoesNotBreakRendering() {
        service().sendWelcome("user@example.com", null);
        verify(mailer).send(eq("user@example.com"), any(), any(), any());
    }
}
