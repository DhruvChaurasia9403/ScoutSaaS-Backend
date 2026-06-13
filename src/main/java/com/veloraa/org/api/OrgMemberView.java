package com.veloraa.org.api;

import java.util.UUID;

/** A member of an organization and their role. */
public record OrgMemberView(UUID userId, OrgRole role) {
}
