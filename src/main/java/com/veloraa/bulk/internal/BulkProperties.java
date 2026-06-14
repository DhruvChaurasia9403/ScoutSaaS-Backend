package com.veloraa.bulk.internal;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Binds {@code veloraa.bulk.*} — economics + pacing of the bulk auto-sender. */
@ConfigurationProperties(prefix = "veloraa.bulk")
public class BulkProperties {

    /** Master switch for the worker + endpoints. */
    private boolean enabled = true;
    /** Credits charged per lead (covers AI analyze + draft + send). Informational for the estimate; the actual
     *  charge happens via the analyze/generate flows. */
    private int creditsPerLead = 2;
    /** Max sends per job per UTC day. Kept under Gmail's ~50/day so manual sends still have headroom. */
    private int dailySendCap = 40;
    /** How many items one worker tick processes per job (gentle pacing). */
    private int batchPerTick = 5;
    /** Hard ceiling on a single job's size. */
    private int maxBatch = 200;

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public int getCreditsPerLead() {
        return creditsPerLead;
    }

    public void setCreditsPerLead(int creditsPerLead) {
        this.creditsPerLead = creditsPerLead;
    }

    public int getDailySendCap() {
        return dailySendCap;
    }

    public void setDailySendCap(int dailySendCap) {
        this.dailySendCap = dailySendCap;
    }

    public int getBatchPerTick() {
        return batchPerTick;
    }

    public void setBatchPerTick(int batchPerTick) {
        this.batchPerTick = batchPerTick;
    }

    public int getMaxBatch() {
        return maxBatch;
    }

    public void setMaxBatch(int maxBatch) {
        this.maxBatch = maxBatch;
    }
}
