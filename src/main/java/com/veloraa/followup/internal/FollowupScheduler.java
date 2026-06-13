package com.veloraa.followup.internal;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Fires due follow-up steps. Disabled in tests via {@code veloraa.scheduling.enabled=false}. */
@Component
class FollowupScheduler {

    private final FollowupService followupService;

    FollowupScheduler(FollowupService followupService) {
        this.followupService = followupService;
    }

    @Scheduled(cron = "${veloraa.followup.cron:0 * * * * *}")
    void runDueSteps() {
        followupService.runDueSteps();
    }
}
