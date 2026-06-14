package com.veloraa.bulk.internal;

import com.veloraa.shared.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/** One lead within a bulk-send job. */
@Entity
@Table(name = "bulk_send_items")
class BulkSendItem extends BaseEntity {

    @Column(name = "job_id", nullable = false, updatable = false)
    private UUID jobId;

    @Column(name = "org_lead_id", nullable = false, updatable = false)
    private UUID orgLeadId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private BulkItemStatus status = BulkItemStatus.PENDING;

    @Column(name = "detail")
    private String detail;

    @Column(name = "processed_at")
    private Instant processedAt;

    protected BulkSendItem() {
    }

    BulkSendItem(UUID jobId, UUID orgLeadId) {
        this.jobId = jobId;
        this.orgLeadId = orgLeadId;
        this.status = BulkItemStatus.PENDING;
    }

    UUID getJobId() {
        return jobId;
    }

    UUID getOrgLeadId() {
        return orgLeadId;
    }

    BulkItemStatus getStatus() {
        return status;
    }

    void markSending() {
        this.status = BulkItemStatus.SENDING;
    }

    void markSent() {
        this.status = BulkItemStatus.SENT;
        this.processedAt = Instant.now();
    }

    void markSkipped(String detail) {
        this.status = BulkItemStatus.SKIPPED;
        this.detail = truncate(detail);
        this.processedAt = Instant.now();
    }

    void markFailed(String detail) {
        this.status = BulkItemStatus.FAILED;
        this.detail = truncate(detail);
        this.processedAt = Instant.now();
    }

    void requeue() {
        this.status = BulkItemStatus.PENDING;
    }

    private static String truncate(String value) {
        if (value == null) {
            return null;
        }
        return value.length() <= 200 ? value : value.substring(0, 200);
    }
}
