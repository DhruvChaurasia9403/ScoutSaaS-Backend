package com.veloraa.auth.internal;

import com.veloraa.shared.error.AppException;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Context-free coverage of the single-use token lifecycle: issue invalidates prior
 * tokens and returns a raw token; consume enforces purpose, expiry and single-use.
 */
class AuthTokenServiceTest {

    private final UserAuthTokenRepository repo = mock(UserAuthTokenRepository.class);
    private final AuthTokenService service = new AuthTokenService(repo);

    private UserAuthToken issueAndCapture(UUID userId, TokenPurpose purpose, Duration ttl, StringBuilder rawOut) {
        when(repo.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        rawOut.append(service.issue(userId, purpose, ttl));
        ArgumentCaptor<UserAuthToken> captor = ArgumentCaptor.forClass(UserAuthToken.class);
        verify(repo, atLeastOnce()).save(captor.capture());
        return captor.getValue();
    }

    @Test
    void issueInvalidatesOutstandingAndReturnsRawToken() {
        UUID userId = UUID.randomUUID();
        StringBuilder raw = new StringBuilder();
        UserAuthToken saved = issueAndCapture(userId, TokenPurpose.EMAIL_VERIFY, Duration.ofHours(24), raw);
        verify(repo).invalidateOutstanding(eq(userId), eq(TokenPurpose.EMAIL_VERIFY), any());
        assertFalse(raw.toString().isBlank());
        assertEquals(userId, saved.getUserId());
        assertEquals(TokenPurpose.EMAIL_VERIFY, saved.getPurpose());
    }

    @Test
    void consumeHappyPathReturnsUserAndMarksUsed() {
        UUID userId = UUID.randomUUID();
        StringBuilder raw = new StringBuilder();
        UserAuthToken saved = issueAndCapture(userId, TokenPurpose.PASSWORD_RESET, Duration.ofHours(1), raw);
        when(repo.findByTokenHash(any())).thenReturn(Optional.of(saved));

        UUID result = service.consume(raw.toString(), TokenPurpose.PASSWORD_RESET);

        assertEquals(userId, result);
        assertTrue(saved.isUsed());
    }

    @Test
    void consumeRejectsWrongPurpose() {
        StringBuilder raw = new StringBuilder();
        UserAuthToken saved = issueAndCapture(UUID.randomUUID(), TokenPurpose.PASSWORD_RESET, Duration.ofHours(1), raw);
        when(repo.findByTokenHash(any())).thenReturn(Optional.of(saved));
        assertThrows(AppException.class, () -> service.consume(raw.toString(), TokenPurpose.EMAIL_VERIFY));
    }

    @Test
    void consumeRejectsExpired() {
        StringBuilder raw = new StringBuilder();
        UserAuthToken saved = issueAndCapture(UUID.randomUUID(), TokenPurpose.EMAIL_VERIFY, Duration.ofHours(-1), raw);
        when(repo.findByTokenHash(any())).thenReturn(Optional.of(saved));
        assertThrows(AppException.class, () -> service.consume(raw.toString(), TokenPurpose.EMAIL_VERIFY));
    }

    @Test
    void consumeRejectsAlreadyUsed() {
        StringBuilder raw = new StringBuilder();
        UserAuthToken saved = issueAndCapture(UUID.randomUUID(), TokenPurpose.EMAIL_VERIFY, Duration.ofHours(1), raw);
        saved.markUsed(Instant.now());
        when(repo.findByTokenHash(any())).thenReturn(Optional.of(saved));
        assertThrows(AppException.class, () -> service.consume(raw.toString(), TokenPurpose.EMAIL_VERIFY));
    }

    @Test
    void consumeRejectsUnknownToken() {
        when(repo.findByTokenHash(any())).thenReturn(Optional.empty());
        assertThrows(AppException.class, () -> service.consume("not-a-real-token", TokenPurpose.EMAIL_VERIFY));
    }
}
