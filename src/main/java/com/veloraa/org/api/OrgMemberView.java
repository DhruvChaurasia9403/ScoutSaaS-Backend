package com.veloraa.org.api;

import java.util.UUID;

/** A member of an organization, their role, and the owner-assigned display name (nullable). */
public record OrgMemberView(UUID userId, OrgRole role, String displayName) {
}
