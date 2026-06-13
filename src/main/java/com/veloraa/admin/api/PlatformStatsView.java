package com.veloraa.admin.api;

/** Platform-wide totals for the admin overview. */
public record PlatformStatsView(long organizations, long users) {
}
