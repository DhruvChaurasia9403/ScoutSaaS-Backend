package com.veloraa.admin.api;

/**
 * Platform-wide totals for the admin monitor.
 *
 * @param organizations     total workspaces
 * @param users             total registered users
 * @param leadsInPool       businesses discovered into the shared pool
 * @param creditsPurchased  credits ever bought via packs
 * @param creditsConsumed   credits spent on operations (captured holds)
 * @param creditsOutstanding credits currently live (unspent, unexpired)
 */
public record PlatformStatsView(
        long organizations,
        long users,
        long leadsInPool,
        long creditsPurchased,
        long creditsConsumed,
        long creditsOutstanding) {
}
