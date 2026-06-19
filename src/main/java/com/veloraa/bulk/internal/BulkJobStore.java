package com.veloraa.bulk.internal;

import com.veloraa.bulk.api.BulkJobStatus;
import com.veloraa.bulk.api.BulkJobView;
import com.veloraa.shared.error.AppException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * All transactional persistence for bulk jobs/items. The worker calls these between
 * (independently-committed) facade calls, so each state change commits on its own —
 * a crash can never roll back an email that was actually sent.
 */
@Service
class BulkJobStore {

    private final BulkSendJobRepository jobs;
    private final BulkSendItemRepository items;

    BulkJobStore(BulkSendJobRepository jobs, BulkSendItemRepository items) {
        this.jobs = jobs;
        this.items = items;
    }

    @Transactional
    BulkJobView createJob(UUID organizationId, UUID userId, boolean notify, List<UUID> leadIds) {
        BulkSendJob job = jobs.save(new BulkSendJob(organizationId, userId, notify, leadIds.size()));
        for (UUID orgLeadId : leadIds) {
            items.save(new BulkSendItem(job.getId(), orgLeadId));
        }
        return toView(job);
    }

    @Transactional(readOnly = true)
    List<UUID> activeJobIds() {
        return jobs.findByStatusIn(List.of(BulkJobStatus.RUNNING, BulkJobStatus.PAUSED))
                .stream().map(BulkSendJob::getId).toList();
    }

    /** Mark any SENDING items (left over from a crash) FAILED so the job can finish; never re-sent. */
    @Transactional
    void reclaimStaleSending(UUID jobId) {
        List<BulkSendItem> stale = items.findByJobIdAndStatus(jobId, BulkItemStatus.SENDING);
        if (stale.isEmpty()) {
            return;
        }
        BulkSendJob job = jobs.findById(jobId).orElse(null);
        for (BulkSendItem item : stale) {
            item.markFailed("interrupted");
            if (job != null) {
                job.recordFailed();
            }
        }
    }

    /** Start a tick for a job: reset the daily counter if it's a new day. Returns null if not active. */
    @Transactional
    JobRun beginTick(UUID jobId) {
        BulkSendJob job = jobs.findById(jobId).filter(BulkSendJob::isActive).orElse(null);
        if (job == null) {
            return null;
        }
        job.resetDailyIfNeeded(LocalDate.now(ZoneOffset.UTC));
        return new JobRun(job.getOrganizationId(), job.getUserId(), job.getSentToday());
    }

    /**
     * Atomically claim the next PENDING item (mark SENDING). Null when none remain — or when the
     * job is no longer active, so a cancel (or pause) lands within the current in-flight tick instead
     * of only at the next one. The already-claimed item finishes and is recorded; no NEW work starts.
     */
    @Transactional
    Claim claimNext(UUID jobId) {
        BulkSendJob job = jobs.findById(jobId).filter(BulkSendJob::isActive).orElse(null);
        if (job == null) {
            return null;
        }
        return items.findFirstByJobIdAndStatus(jobId, BulkItemStatus.PENDING)
                .map(item -> {
                    item.markSending();
                    return new Claim(item.getId(), item.getOrgLeadId());
                })
                .orElse(null);
    }

    @Transactional
    void recordSent(UUID jobId, UUID itemId) {
        items.findById(itemId).ifPresent(BulkSendItem::markSent);
        jobs.findById(jobId).ifPresent(BulkSendJob::recordSent);
    }

    @Transactional
    void recordSkipped(UUID jobId, UUID itemId, String detail) {
        items.findById(itemId).ifPresent(item -> item.markSkipped(detail));
        jobs.findById(jobId).ifPresent(BulkSendJob::recordSkipped);
    }

    @Transactional
    void recordFailed(UUID jobId, UUID itemId, String detail) {
        items.findById(itemId).ifPresent(item -> item.markFailed(detail));
        jobs.findById(jobId).ifPresent(BulkSendJob::recordFailed);
    }

    /** A transient block (Gmail cap / low credits): requeue the item and pause the job. */
    @Transactional
    void requeueAndPause(UUID jobId, UUID itemId, String reason) {
        items.findById(itemId).ifPresent(BulkSendItem::requeue);
        jobs.findById(jobId).ifPresent(job -> job.pause(reason));
    }

    @Transactional
    void pause(UUID jobId, String reason) {
        jobs.findById(jobId).ifPresent(job -> job.pause(reason));
    }

    /** Finish the job if no work remains. Returns whether it just finished + the counts (for the email). */
    @Transactional
    FinishResult finishIfDone(UUID jobId) {
        BulkSendJob job = jobs.findById(jobId).orElse(null);
        if (job == null || !job.isActive()) {
            return FinishResult.notDone();
        }
        long remaining = items.countByJobIdAndStatusIn(jobId,
                List.of(BulkItemStatus.PENDING, BulkItemStatus.SENDING));
        if (remaining > 0) {
            return FinishResult.notDone();
        }
        job.finish();
        return new FinishResult(true, job.isNotify(), job.getSent(), job.getSkipped(), job.getFailed());
        // (FinishResult.shouldNotify carries job.isNotify())
    }

    @Transactional(readOnly = true)
    boolean hasActive(UUID organizationId) {
        return jobs.existsByOrganizationIdAndStatusIn(organizationId,
                List.of(BulkJobStatus.RUNNING, BulkJobStatus.PAUSED));
    }

    @Transactional(readOnly = true)
    Optional<BulkJobView> latestFor(UUID organizationId) {
        return jobs.findFirstByOrganizationIdOrderByCreatedAtDesc(organizationId).map(BulkJobStore::toView);
    }

    @Transactional
    BulkJobView cancel(UUID organizationId, UUID jobId) {
        BulkSendJob job = jobs.findById(jobId)
                .filter(j -> j.getOrganizationId().equals(organizationId))
                .orElseThrow(() -> AppException.notFound("Bulk job not found."));
        if (job.isActive()) {
            job.cancel();
        }
        return toView(job);
    }

    static BulkJobView toView(BulkSendJob job) {
        return new BulkJobView(job.getId(), job.getStatus(), job.getTotal(), job.getSent(),
                job.getSkipped(), job.getFailed(), job.getPauseReason(), job.getCreatedAt(), job.getFinishedAt());
    }

    record JobRun(UUID organizationId, UUID userId, int sentToday) {
    }

    record Claim(UUID itemId, UUID orgLeadId) {
    }

    record FinishResult(boolean finished, boolean shouldNotify, int sent, int skipped, int failed) {
        static FinishResult notDone() {
            return new FinishResult(false, false, 0, 0, 0);
        }
    }
}
