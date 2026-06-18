package com.veloraa.aicost.internal;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Binds {@code veloraa.aicost.*}. */
@ConfigurationProperties(prefix = "veloraa.aicost")
public class AiUsageProperties {

    /**
     * Platform-wide safety ceiling on billable AI operations per org per UTC day. The real
     * per-org limit is the plan's {@code dailyAiCap}; this is only a backstop (and a test knob)
     * applied as {@code min(planCap, dailyLimit)}, so it's set far above the top plan's cap and
     * never lowers a paid plan in practice.
     */
    private int dailyLimit = 100_000;

    public int getDailyLimit() {
        return dailyLimit;
    }

    public void setDailyLimit(int dailyLimit) {
        this.dailyLimit = dailyLimit;
    }
}
