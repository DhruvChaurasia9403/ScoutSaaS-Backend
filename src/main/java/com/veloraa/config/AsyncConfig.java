package com.veloraa.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;

/**
 * Enables {@code @Async} so best-effort side work (e.g. recording approximate login
 * location) runs off the request thread on Spring Boot's managed task executor.
 */
@Configuration
@EnableAsync
class AsyncConfig {
}
