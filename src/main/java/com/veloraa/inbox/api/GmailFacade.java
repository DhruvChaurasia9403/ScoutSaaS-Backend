package com.veloraa.inbox.api;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

/** Per-user Gmail: connect the account, send mail as that user, and read replies. */
public interface GmailFacade {

    /** Begin the connect flow: returns the consent URL plus the opaque state to set as a CSRF cookie. */
    ConnectStart beginConnect(UUID userId);

    /** Complete the connect flow from the OAuth callback (state encodes the user). */
    GmailStatus completeConnect(String state, String code);

    GmailStatus status(UUID userId);

    /** Send an email as the user's connected Gmail. Enforces the daily send cap. */
    SendResult sendAs(UUID userId, String toEmail, String subject, String body);

    /**
     * For each given thread, the latest inbound reply (a message NOT from the
     * connected account). Returns empty if the user has no connection or did not
     * grant the read scope. Threads that error are skipped, not fatal.
     */
    List<ReplyInfo> fetchThreadReplies(UUID userId, Collection<String> threadIds);

    record ConnectStart(String url, String state) {
    }

    record SendResult(String messageId, String threadId) {
    }

    record ReplyInfo(String threadId, String fromEmail, Instant receivedAt, String snippet) {
    }
}
