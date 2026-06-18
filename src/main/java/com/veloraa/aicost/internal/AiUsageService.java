package com.veloraa.aicost.internal;

import com.veloraa.aicost.api.AiUsageFacade;
import com.veloraa.shared.error.AppException;
import com.veloraa.shared.error.ErrorCode;
import com.veloraa.subscription.api.SubscriptionFacade;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.UUID;

@Service
class AiUsageService implements AiUsageFacade {

    private final AiUsageRepository usage;
    private final AiUsageProperties properties;
    private final SubscriptionFacade subscriptions;

    AiUsageService(AiUsageRepository usage, AiUsageProperties properties, SubscriptionFacade subscriptions) {
        this.usage = usage;
        this.properties = properties;
        this.subscriptions = subscriptions;
    }

    @Override
    public void enforceDailyLimit(UUID organizationId) {
        int cap = dailyCap(organizationId);
        if (countToday(organizationId) >= cap) {
            throw new AppException(ErrorCode.RATE_LIMITED,
                    "Daily AI limit (" + cap
                            + ") reached for this plan; it resets at 00:00 UTC. Upgrade for a higher cap.");
        }
    }

    /**
     * The org's per-day AI-action cap: the plan's cap, bounded by the platform safety ceiling
     * ({@code veloraa.aicost.daily-limit}). The ceiling defaults far above any plan, so in
     * practice the plan cap wins; it only bites as a backstop (or when a test lowers it).
     */
    private int dailyCap(UUID organizationId) {
        int planCap = subscriptions.dailyAiCap(organizationId);
        int ceiling = properties.getDailyLimit();
        return planCap > 0 ? Math.min(planCap, ceiling) : ceiling;
    }

    @Override
    @Transactional
    public void record(UUID organizationId, String operation, String model) {
        usage.save(new AiUsage(organizationId, operation, model));
    }

    @Override
    public int usedToday(UUID organizationId) {
        return (int) countToday(organizationId);
    }

    private long countToday(UUID organizationId) {
        Instant startOfDay = LocalDate.now(ZoneOffset.UTC).atStartOfDay(ZoneOffset.UTC).toInstant();
        return usage.countByOrganizationIdAndCreatedAtGreaterThanEqual(organizationId, startOfDay);
    }
}
