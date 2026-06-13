package com.veloraa.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Enables {@code @Scheduled} jobs (credit maintenance, follow-up sends). Gated by
 * a property so the test suite can turn all scheduling off
 * ({@code veloraa.scheduling.enabled=false}) and stay deterministic. Enabled by
 * default everywhere else.
 *
 * <p>Single-instance only for now: when we run multiple instances, add ShedLock so
 * each scheduled job runs once across the fleet.
 */
@Configuration
@EnableScheduling
@ConditionalOnProperty(prefix = "veloraa.scheduling", name = "enabled", havingValue = "true", matchIfMissing = true)
public class SchedulingConfig {
}
