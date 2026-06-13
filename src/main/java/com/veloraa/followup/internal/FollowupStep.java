package com.veloraa.followup.internal;

import com.veloraa.followup.api.StepStatus;
import com.veloraa.shared.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "followup_steps")
public class FollowupStep extends BaseEntity {

    @Column(name = "sequence_id", nullable = false, updatable = false)
    private UUID sequenceId;

    @Column(name = "step_order", nullable = false, updatable = false)
    private int stepOrder;

    @Column(name = "run_at", nullable = false)
    private Instant runAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private StepStatus status = StepStatus.PENDING;

    @Column(name = "sent_at")
    private Instant sentAt;

    protected FollowupStep() {
    }

    FollowupStep(UUID sequenceId, int stepOrder, Instant runAt) {
        this.sequenceId = sequenceId;
        this.stepOrder = stepOrder;
        this.runAt = runAt;
        this.status = StepStatus.PENDING;
    }

    public UUID getSequenceId() {
        return sequenceId;
    }

    public int getStepOrder() {
        return stepOrder;
    }

    public Instant getRunAt() {
        return runAt;
    }

    public StepStatus getStatus() {
        return status;
    }

    public Instant getSentAt() {
        return sentAt;
    }

    void markSent() {
        this.status = StepStatus.SENT;
        this.sentAt = Instant.now();
    }

    void markSkipped() {
        this.status = StepStatus.SKIPPED;
    }

    void cancel() {
        this.status = StepStatus.CANCELLED;
    }
}
