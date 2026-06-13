package com.veloraa.inbox.internal;

import com.veloraa.inbox.api.GmailFacade;
import com.veloraa.shared.crypto.TokenCrypto;
import com.veloraa.shared.error.AppException;
import com.veloraa.shared.error.ErrorCode;
import com.veloraa.shared.id.UuidV7;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

/** Gmail send path: connection required, daily limit enforced (Gmail client stubbed). */
@SpringBootTest
@ActiveProfiles("local")
@TestPropertySource(properties = "veloraa.inbox.gmail.send-daily-limit=2")
class InboxSendTest {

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
        when(gmailClient.sendMessage(anyString(), anyString(), anyString(), anyString(), anyString()))
                .thenReturn(new GmailClient.SentMessage("gmail-msg-1", "thread-1"));
    }

    private UUID seedUser() {
        UUID userId = UuidV7.generate();
        String suffix = UUID.randomUUID().toString().substring(0, 12);
        jdbc.update("INSERT INTO users (id, google_sub, email, name) VALUES (?, ?, ?, ?)",
                userId, "sub-" + suffix, suffix + "@test.dev", "Test User");
        return userId;
    }

    private UUID seedUserWithGmail() {
        UUID userId = seedUser();
        connections.save(new GmailConnection(userId, "me@gmail.test",
                crypto.encrypt("access-token"), crypto.encrypt("refresh-token"),
                Instant.now().plusSeconds(3600), true));
        return userId;
    }

    @Test
    void sendRequiresConnectedGmail() {
        UUID userId = seedUser();
        assertThatThrownBy(() -> gmail.sendAs(userId, "to@example.com", "Subject", "Body"))
                .isInstanceOfSatisfying(AppException.class,
                        e -> assertThat(e.code()).isEqualTo(ErrorCode.VALIDATION_ERROR));
    }

    @Test
    void sendReturnsProviderMessageId() {
        UUID userId = seedUserWithGmail();
        GmailFacade.SendResult result = gmail.sendAs(userId, "to@example.com", "Subject", "Body");
        assertThat(result.messageId()).isEqualTo("gmail-msg-1");
        assertThat(result.threadId()).isEqualTo("thread-1");
    }

    @Test
    void dailySendLimitIsEnforced() {
        UUID userId = seedUserWithGmail(); // limit = 2 (TestPropertySource)
        gmail.sendAs(userId, "a@example.com", "s", "b");
        gmail.sendAs(userId, "b@example.com", "s", "b");
        assertThatThrownBy(() -> gmail.sendAs(userId, "c@example.com", "s", "b"))
                .isInstanceOfSatisfying(AppException.class,
                        e -> assertThat(e.code()).isEqualTo(ErrorCode.RATE_LIMITED));
    }
}
