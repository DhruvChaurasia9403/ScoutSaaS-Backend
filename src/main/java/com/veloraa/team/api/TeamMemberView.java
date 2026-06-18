package com.veloraa.team.api;

import java.util.UUID;

/** A current member of the organization. */
public record TeamMemberView(UUID userId, String email, String role, boolean owner) {
}
