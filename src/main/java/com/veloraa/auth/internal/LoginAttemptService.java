package com.veloraa.auth.internal;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.UUID;

/**
 * Per-account brute-force lockout: after {@link #MAX_FAILURES} failed password
 * attempts the account is locked for {@link #LOCK_DURATION}. Independent of the IP
 * rate limiter, so it can't be sidestepped by rotating IPs.
 *
 * <p>{@link #recordFailure} runs in its OWN transaction (REQUIRES_NEW) so the
 * increment commits even though the calling login flow throws and rolls back.
 */
@Service
class LoginAttemptService {

    static final int MAX_FAILURES = 5;
    static final Duration LOCK_DURATION = Duration.ofMinutes(15);

    private final UserRepository users;

    LoginAttemptService(UserRepository users) {
        this.users = users;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    void recordFailure(UUID userId) {
        users.findById(userId).ifPresent(user -> user.registerFailedLogin(MAX_FAILURES, LOCK_DURATION));
    }
}
