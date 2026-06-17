package com.veloraa.subscription.internal;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Rolls subscription periods forward and grants the next monthly allowance. Runs hourly
 * (a period that ended is renewed at the next tick). Disabled in tests via
 * {@code veloraa.scheduling.enabled=false} (which gates {@code @EnableScheduling}).
 */
@Component
class SubscriptionScheduler {

    private final SubscriptionService subscriptions;

    SubscriptionScheduler(SubscriptionService subscriptions) {
        this.subscriptions = subscriptions;
    }

    @Scheduled(cron = "${veloraa.subscription.renew-cron:0 0 * * * *}")
    void renew() {
        subscriptions.renewDue();
    }
}
