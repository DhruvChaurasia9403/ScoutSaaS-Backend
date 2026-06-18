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

    /** Announce offers the moment they start (checked every 5 minutes). */
    @Scheduled(cron = "${veloraa.subscription.offer-cron:0 */5 * * * *}")
    void announceOffers() {
        subscriptions.notifyStartedOffers();
    }

    /** Remind orgs whose plan renews in ~3 days that their credits reset (once daily, 09:00 UTC). */
    @Scheduled(cron = "${veloraa.subscription.reminder-cron:0 0 9 * * *}")
    void remindExpiringSoon() {
        subscriptions.remindExpiringSoon();
    }
}
