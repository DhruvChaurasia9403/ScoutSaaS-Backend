package com.veloraa.discovery.web;

import com.veloraa.discovery.api.DiscoveryFacade;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.Map;

/**
 * Public, unauthenticated social-proof counters for the marketing landing page (e.g. total
 * businesses discovered). Cached in-memory for a minute so anonymous traffic can't turn this
 * into a steady stream of COUNT(*) queries.
 */
@RestController
@RequestMapping("/api/v1/stats")
class PublicStatsController {

    private static final long TTL_SECONDS = 60;

    private final DiscoveryFacade discovery;
    private volatile long cachedBusinesses;
    private volatile long cachedAtEpochSecond;

    PublicStatsController(DiscoveryFacade discovery) {
        this.discovery = discovery;
    }

    @GetMapping
    Map<String, Long> stats() {
        long now = Instant.now().getEpochSecond();
        if (now - cachedAtEpochSecond > TTL_SECONDS) {
            cachedBusinesses = discovery.totalBusinesses();
            cachedAtEpochSecond = now;
        }
        return Map.of("businesses", cachedBusinesses);
    }
}
