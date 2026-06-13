package com.veloraa.inbox.internal;

import java.time.Instant;
import java.util.List;

/**
 * Low-level Gmail operations. Behind an interface so send/read logic is testable
 * without real network calls.
 */
interface GmailClient {

    /** Exchange a refresh token for a new access token. */
    RefreshedToken refresh(String refreshToken);

    /** Send a plain-text email as the user; returns the provider message + thread ids. */
    SentMessage sendMessage(String accessToken, String fromEmail, String toEmail, String subject, String body);

    /**
     * Inbound messages in a thread — those NOT from {@code ownerEmail} — used to
     * detect a reply. Requires the gmail.readonly scope.
     */
    List<InboundMessage> threadInboundMessages(String accessToken, String ownerEmail, String threadId);

    record RefreshedToken(String accessToken, Instant expiresAt) {
    }

    record SentMessage(String messageId, String threadId) {
    }

    record InboundMessage(String fromEmail, Instant receivedAt, String snippet) {
    }
}
