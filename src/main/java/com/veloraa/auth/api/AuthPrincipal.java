package com.veloraa.auth.api;

import java.util.UUID;

/**
 * The authenticated caller, stored as the Spring Security principal. Controllers
 * read it via {@code @AuthenticationPrincipal AuthPrincipal}.
 */
public record AuthPrincipal(UUID userId, String email, PlatformRole role) {
}
