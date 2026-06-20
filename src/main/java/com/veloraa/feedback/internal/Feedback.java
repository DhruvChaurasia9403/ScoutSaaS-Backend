package com.veloraa.feedback.internal;

import com.veloraa.shared.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.util.UUID;

/** One product rating + review left by a user. */
@Entity
@Table(name = "feedback")
class Feedback extends BaseEntity {

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "organization_id")
    private UUID organizationId;

    @Column(name = "rating", nullable = false)
    private int rating;

    @Column(name = "comment", length = 2000)
    private String comment;

    /** When true this review may be shown publicly (future testimonials). Defaults off. */
    @Column(name = "published", nullable = false)
    private boolean published = false;

    protected Feedback() {
    }

    Feedback(UUID userId, UUID organizationId, int rating, String comment) {
        this.userId = userId;
        this.organizationId = organizationId;
        this.rating = rating;
        this.comment = comment;
    }

    UUID getUserId() {
        return userId;
    }

    int getRating() {
        return rating;
    }

    String getComment() {
        return comment;
    }

    boolean isPublished() {
        return published;
    }

    void setPublished(boolean published) {
        this.published = published;
    }
}
