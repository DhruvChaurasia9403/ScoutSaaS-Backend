package com.veloraa.team.api;

import java.util.UUID;

/** Result of accepting an invite: which org the user just joined. */
public record AcceptInviteView(UUID organizationId, String organizationName, String role) {
}
