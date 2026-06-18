package com.veloraa.team.api;

import java.time.Instant;
import java.util.UUID;

/** A pending invitation shown in the team settings. */
public record TeamInviteView(UUID id, String email, String role, Instant invitedAt, Instant expiresAt) {
}
