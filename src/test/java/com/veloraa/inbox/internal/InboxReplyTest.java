package com.veloraa.inbox.internal;

import com.veloraa.inbox.api.GmailFacade;
import com.veloraa.shared.crypto.TokenCrypto;
import com.veloraa.shared.id.UuidV7;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Gmail reply reads: latest inbound wins, read scope required, bad threads skipped (client stubbed). */
@SpringBootTest
@ActiveProfiles("local")
class InboxReplyTest {

    @Autowired
    private GmailFacade gmail;
    @Autowired
    private GmailConnectionRepository connections;
    @Autowired
    private TokenCrypto crypto;
    @Autowired
    private JdbcTemplate jdbc;

    @MockitoBean
    private GmailClient gmailClient;

    @BeforeEach
    void reset() {
        jdbc.execute("TRUNCATE TABLE users CASCADE"); // cascades to oauth_connections
    }

    @Test
    void returnsLatestInboundReplyPerThread() {
        UUID userId = seedConnection(true);
        Instant older = Instant.now().minusSeconds(600);
        Instant newer = Instant.now().minusSeconds(60);
        when(gmailClient.threadInboundMessages(anyString(), eq("me@gmail.test"), eq("t1"))).thenReturn(List.of(
                new GmailClient.InboundMessage("lead@biz.com", older, "older"),
                new GmailClient.InboundMessage("lead@biz.com", newer, "newer")));

        List<GmailFacade.ReplyInfo> replies = gmail.fetchThreadReplies(userId, List.of("t1"));

        assertThat(replies).hasSize(1);
        assertThat(replies.get(0).threadId()).isEqualTo("t1");
        assertThat(replies.get(0).fromEmail()).isEqualTo("lead@biz.com");
        assertThat(replies.get(0).snippet()).isEqualTo("newer");
    }

    @Test
    void noRepliesWhenReadScopeNotGranted() {
        UUID userId = seedConnection(false);

        List<GmailFacade.ReplyInfo> replies = gmail.fetchThreadReplies(userId, List.of("t1"));

        assertThat(replies).isEmpty();
        verify(gmailClient, never()).threadInboundMessages(anyString(), anyString(), anyString());
    }

    @Test
    void noRepliesWhenNoConnection() {
        assertThat(gmail.fetchThreadReplies(UuidV7.generate(), List.of("t1"))).isEmpty();
    }

    @Test
    void aThreadThatErrorsIsSkippedNotFatal() {
        UUID userId = seedConnection(true);
        when(gmailClient.threadInboundMessages(anyString(), anyString(), eq("bad")))
                .thenThrow(new RuntimeException("boom"));
        when(gmailClient.threadInboundMessages(anyString(), anyString(), eq("good")))
                .thenReturn(List.of(new GmailClient.InboundMessage("lead@biz.com", Instant.now(), "ok")));

        List<GmailFacade.ReplyInfo> replies = gmail.fetchThreadReplies(userId, List.of("bad", "good"));

        assertThat(replies).hasSize(1);
        assertThat(replies.get(0).threadId()).isEqualTo("good");
    }

    private UUID seedConnection(boolean canRead) {
        UUID userId = UuidV7.generate();
        String suffix = UUID.randomUUID().toString().substring(0, 12);
        jdbc.update("INSERT INTO users (id, google_sub, email, name) VALUES (?, ?, ?, ?)",
                userId, "sub-" + suffix, suffix + "@test.dev", "Test User");
        connections.save(new GmailConnection(userId, "me@gmail.test",
                crypto.encrypt("access-token"), crypto.encrypt("refresh-token"),
                Instant.now().plusSeconds(3600), canRead));
        return userId;
    }
}
