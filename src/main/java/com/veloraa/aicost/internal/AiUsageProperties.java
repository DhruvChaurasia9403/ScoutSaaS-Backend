package com.veloraa.aicost.internal;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Binds {@code veloraa.aicost.*}. */
@ConfigurationProperties(prefix = "veloraa.aicost")
public class AiUsageProperties {

    /** Max billable AI operations per org per UTC day. */
    private int dailyLimit = 200;

    public int getDailyLimit() {
        return dailyLimit;
    }

    public void setDailyLimit(int dailyLimit) {
        this.dailyLimit = dailyLimit;
    }
}
