package com.veloraa.acquisition.internal;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Polls Gmail for replies to sent outreach. Disabled in tests via {@code veloraa.scheduling.enabled=false}. */
@Component
class ReplySyncScheduler {

    private final ReplySyncService replySync;

    ReplySyncScheduler(ReplySyncService replySync) {
        this.replySync = replySync;
    }

    @Scheduled(cron = "${veloraa.replysync.cron:0 */5 * * * *}")
    void syncReplies() {
        replySync.syncReplies();
    }
}
