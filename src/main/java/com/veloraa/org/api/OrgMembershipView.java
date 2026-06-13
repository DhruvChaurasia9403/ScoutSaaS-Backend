package com.veloraa.org.api;

import java.util.UUID;

/** A user's membership in one organization, including the org's display fields. */
public record OrgMembershipView(UUID organizationId, String name, String slug, OrgRole role, boolean personal) {
}
