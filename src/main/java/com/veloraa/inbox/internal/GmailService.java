package com.veloraa.inbox.internal;

import com.veloraa.inbox.api.GmailFacade;
import com.veloraa.inbox.api.GmailStatus;
import com.veloraa.shared.crypto.TokenCrypto;
import com.veloraa.shared.error.AppException;
import com.veloraa.shared.error.ErrorCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

@Service
class GmailService implements GmailFacade {

    private static final Logger log = LoggerFactory.getLogger(GmailService.class);
    private static final String PROVIDER = "GMAIL";

    private final GmailConnectionRepository connections;
    private final GmailOAuthService oauth;
    private final GmailClient gmailClient;
    private final TokenCrypto crypto;
    private final GmailProperties properties;

    GmailService(GmailConnectionRepository connections, GmailOAuthService oauth, GmailClient gmailClient,
                 TokenCrypto crypto, GmailProperties properties) {
        this.connections = connections;
        this.oauth = oauth;
        this.gmailClient = gmailClient;
        this.crypto = crypto;
        this.properties = properties;
    }

    @Override
    public ConnectStart beginConnect(UUID userId) {
        String state = makeState(userId);
        return new ConnectStart(oauth.authorizationUrl(state), state);
    }

    @Override
    @Transactional
    public GmailStatus completeConnect(String state, String code) {
        UUID userId = parseState(state);
        GmailOAuthService.ConnectedAccount account = oauth.exchangeCode(code);
        byte[] accessEnc = crypto.encrypt(account.accessToken());
        byte[] refreshEnc = crypto.encrypt(account.refreshToken());

        GmailConnection connection = connections.findByUserIdAndProvider(userId, PROVIDER).orElse(null);
        if (connection == null) {
            connections.save(new GmailConnection(userId, account.email(), accessEnc, refreshEnc,
                    account.expiresAt(), account.canRead()));
        } else {
            connection.connect(account.email(), accessEnc, refreshEnc, account.expiresAt(), account.canRead());
        }
        return new GmailStatus(true, account.email(), account.canRead());
    }

    @Override
    @Transactional(readOnly = true)
    public GmailStatus status(UUID userId) {
        return connections.findByUserIdAndProvider(userId, PROVIDER)
                .map(c -> new GmailStatus(true, c.getProviderEmail(), c.canRead()))
                .orElseGet(() -> new GmailStatus(false, null, false));
    }

    @Override
    @Transactional
    public SendResult sendAs(UUID userId, String toEmail, String subject, String body) {
        GmailConnection connection = connections.findByUserIdAndProvider(userId, PROVIDER)
                .orElseThrow(() -> AppException.validation("Connect your Gmail account before sending."));

        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        if (!connection.withinDailyLimit(today, properties.getSendDailyLimit())) {
            throw new AppException(ErrorCode.RATE_LIMITED,
                    "Daily send limit (" + properties.getSendDailyLimit() + ") reached. Try again tomorrow.");
        }

        GmailClient.SentMessage sent = gmailClient.sendMessage(
                activeAccessToken(connection), connection.getProviderEmail(), toEmail, subject, appendOptOutFooter(body));
        connection.recordSend(today);
        return new SendResult(sent.messageId(), sent.threadId());
    }

    @Override
    @Transactional
    public List<ReplyInfo> fetchThreadReplies(UUID userId, Collection<String> threadIds) {
        GmailConnection connection = connections.findByUserIdAndProvider(userId, PROVIDER).orElse(null);
        if (connection == null || !connection.canRead() || threadIds == null || threadIds.isEmpty()) {
            return List.of();
        }
        String accessToken = activeAccessToken(connection);
        String owner = connection.getProviderEmail();
        List<ReplyInfo> replies = new ArrayList<>();
        for (String threadId : threadIds) {
            if (threadId == null || threadId.isBlank()) {
                continue;
            }
            try {
                gmailClient.threadInboundMessages(accessToken, owner, threadId).stream()
                        .max(Comparator.comparing(GmailClient.InboundMessage::receivedAt))
                        .ifPresent(m -> replies.add(
                                new ReplyInfo(threadId, m.fromEmail(), m.receivedAt(), m.snippet())));
            } catch (RuntimeException e) {
                log.warn("Reply check failed for thread {} (skipping): {}", threadId, e.getMessage());
            }
        }
        return replies;
    }

    /** Current access token for the connection, refreshing (and persisting) it if expired. */
    private String activeAccessToken(GmailConnection connection) {
        if (connection.isAccessTokenExpired(Instant.now())) {
            GmailClient.RefreshedToken refreshed = gmailClient.refresh(crypto.decrypt(connection.getRefreshTokenEnc()));
            connection.refreshedAccessToken(crypto.encrypt(refreshed.accessToken()), refreshed.expiresAt());
            return refreshed.accessToken();
        }
        return crypto.decrypt(connection.getAccessTokenEnc());
    }

    private String appendOptOutFooter(String body) {
        String footer = properties.getOptOutFooter();
        return (footer == null || footer.isBlank()) ? body : body + "\n\n--\n" + footer;
    }

    private String makeState(UUID userId) {
        long expiresAtMillis = Instant.now().plusSeconds(600).toEpochMilli();
        byte[] encrypted = crypto.encrypt(userId + "|" + expiresAtMillis);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(encrypted);
    }

    private UUID parseState(String state) {
        try {
            String plain = crypto.decrypt(Base64.getUrlDecoder().decode(state));
            String[] parts = plain.split("\\|");
            if (Instant.now().toEpochMilli() > Long.parseLong(parts[1])) {
                throw AppException.unauthenticated("Gmail connect link expired; please try again.");
            }
            return UUID.fromString(parts[0]);
        } catch (AppException e) {
            throw e;
        } catch (Exception e) {
            throw AppException.unauthenticated("Invalid Gmail connect state.");
        }
    }
}
