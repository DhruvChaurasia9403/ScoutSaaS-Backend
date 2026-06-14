package com.veloraa.auth.internal;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

interface UserAuthTokenRepository extends JpaRepository<UserAuthToken, UUID> {

    Optional<UserAuthToken> findByTokenHash(String tokenHash);

    /** Most recent token of a purpose for a user — drives the resend throttle. */
    Optional<UserAuthToken> findFirstByUserIdAndPurposeOrderByCreatedAtDesc(UUID userId, TokenPurpose purpose);

    /** Invalidate all outstanding tokens of a purpose for a user (so only the newest link works). */
    @Modifying
    @Query("update UserAuthToken t set t.usedAt = :now "
            + "where t.userId = :userId and t.purpose = :purpose and t.usedAt is null")
    int invalidateOutstanding(@Param("userId") UUID userId,
                              @Param("purpose") TokenPurpose purpose,
                              @Param("now") Instant now);
}
