package com.veloraa.bulk.internal;

import com.veloraa.bulk.api.BulkJobStatus;
import com.veloraa.shared.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** A background bulk-outreach run for one org, driven by {@code BulkSendService}'s worker. */
@Entity
@Table(name = "bulk_send_jobs")
class BulkSendJob extends BaseEntity {

    @Column(name = "organization_id", nullable = false, updatable = false)
    private UUID organizationId;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private BulkJobStatus status = BulkJobStatus.RUNNING;

    @Column(name = "total", nullable = false)
    private int total;

    @Column(name = "sent", nullable = false)
    private int sent;

    @Column(name = "skipped", nullable = false)
    private int skipped;

    @Column(name = "failed", nullable = false)
    private int failed;

    @Column(name = "sent_today", nullable = false)
    private int sentToday;

    @Column(name = "send_day")
    private LocalDate sendDay;

    @Column(name = "notify", nullable = false)
    private boolean notify = true;

    @Column(name = "pause_reason")
    private String pauseReason;

    @Column(name = "finished_at")
    private Instant finishedAt;

    protected BulkSendJob() {
    }

    BulkSendJob(UUID organizationId, UUID userId, boolean notify, int total) {
        this.organizationId = organizationId;
        this.userId = userId;
        this.notify = notify;
        this.total = total;
        this.status = BulkJobStatus.RUNNING;
    }

    UUID getOrganizationId() {
        return organizationId;
    }

    UUID getUserId() {
        return userId;
    }

    BulkJobStatus getStatus() {
        return status;
    }

    int getTotal() {
        return total;
    }

    int getSent() {
        return sent;
    }

    int getSkipped() {
        return skipped;
    }

    int getFailed() {
        return failed;
    }

    int getSentToday() {
        return sentToday;
    }

    boolean isNotify() {
        return notify;
    }

    String getPauseReason() {
        return pauseReason;
    }

    Instant getFinishedAt() {
        return finishedAt;
    }

    boolean isActive() {
        return status == BulkJobStatus.RUNNING || status == BulkJobStatus.PAUSED;
    }

    void resetDailyIfNeeded(LocalDate today) {
        if (!today.equals(sendDay)) {
            this.sentToday = 0;
            this.sendDay = today;
        }
    }

    // Counters always reflect reality (an email that actually went out is counted even if the user
    // cancelled mid-batch), but NONE of these may move a terminal job (CANCELLED/DONE) back to life —
    // that was the bug where a slow in-flight tick un-cancelled the job via markRunning().
    void recordSent() {
        this.sent++;
        this.sentToday++;
        clearPauseIfActive();
    }

    void recordSkipped() {
        this.skipped++;
        clearPauseIfActive();
    }

    void recordFailed() {
        this.failed++;
        clearPauseIfActive();
    }

    /** Resume from a transient pause when work succeeds again — but never resurrect a terminal job. */
    private void clearPauseIfActive() {
        if (status == BulkJobStatus.PAUSED) {
            this.status = BulkJobStatus.RUNNING;
            this.pauseReason = null;
        }
    }

    void pause(String reason) {
        if (status == BulkJobStatus.RUNNING || status == BulkJobStatus.PAUSED) {
            this.status = BulkJobStatus.PAUSED;
            this.pauseReason = reason;
        }
    }

    void finish() {
        this.status = BulkJobStatus.DONE;
        this.pauseReason = null;
        this.finishedAt = Instant.now();
    }

    void cancel() {
        this.status = BulkJobStatus.CANCELLED;
        this.finishedAt = Instant.now();
    }
}
