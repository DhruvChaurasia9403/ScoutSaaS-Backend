package com.veloraa.feedback.internal;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.UUID;

interface FeedbackRepository extends JpaRepository<Feedback, UUID> {

    Page<Feedback> findByOrderByCreatedAtDesc(Pageable pageable);

    @Query("select coalesce(avg(f.rating), 0) from Feedback f")
    double averageRating();
}
