package com.veloraa.analytics.api;

/** The lead funnel: how many leads reached each stage of the discover → win journey. */
public record FunnelView(long discovered, long analyzed, long contacted, long replied, long won) {
}
