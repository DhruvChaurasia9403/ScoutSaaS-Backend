package com.veloraa.alerts.internal;

import com.veloraa.alerts.api.AlertCategory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

interface AlertRepository extends JpaRepository<Alert, UUID> {

    Page<Alert> findByUserIdOrderByCreatedAtDesc(UUID userId, Pageable pageable);

    Page<Alert> findByUserIdAndCategoryOrderByCreatedAtDesc(UUID userId, AlertCategory category, Pageable pageable);

    long countByUserIdAndReadAtIsNull(UUID userId);

    @Query("select a.category as category, count(a) as cnt from Alert a "
            + "where a.userId = :userId and a.readAt is null group by a.category")
    List<CategoryCount> unreadByCategory(@Param("userId") UUID userId);

    @Modifying
    @Query("update Alert a set a.readAt = :now where a.id = :id and a.userId = :userId and a.readAt is null")
    void markRead(@Param("userId") UUID userId, @Param("id") UUID id, @Param("now") Instant now);

    @Modifying
    @Query("update Alert a set a.readAt = :now where a.userId = :userId and a.readAt is null")
    void markAllRead(@Param("userId") UUID userId, @Param("now") Instant now);

    @Modifying
    @Query("update Alert a set a.readAt = :now "
            + "where a.userId = :userId and a.category = :category and a.readAt is null")
    void markCategoryRead(@Param("userId") UUID userId, @Param("category") AlertCategory category,
                          @Param("now") Instant now);

    /** Retention: keep only the newest {@code keep} alerts per user (a nightly housekeeping sweep). */
    @Modifying
    @Query(value = "DELETE FROM alerts a USING ("
            + "  SELECT id, row_number() OVER (PARTITION BY user_id ORDER BY created_at DESC) AS rn FROM alerts"
            + ") t WHERE a.id = t.id AND t.rn > :keep", nativeQuery = true)
    int pruneBeyond(@Param("keep") int keep);

    interface CategoryCount {
        AlertCategory getCategory();

        long getCnt();
    }
}
