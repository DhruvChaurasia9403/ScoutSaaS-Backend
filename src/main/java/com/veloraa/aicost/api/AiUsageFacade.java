package com.veloraa.aicost.api;

import java.util.UUID;

/**
 * Guards and records billable AI operations so one org (or abuser) can't run up
 * the Gemini bill. AI features call {@link #enforceDailyLimit} before spending and
 * {@link #record} after a successful call.
 */
public interface AiUsageFacade {

    /** Throw {@code RATE_LIMITED} if the org has hit its daily AI-operation cap. */
    void enforceDailyLimit(UUID organizationId);

    void record(UUID organizationId, String operation, String model);

    int usedToday(UUID organizationId);
}
