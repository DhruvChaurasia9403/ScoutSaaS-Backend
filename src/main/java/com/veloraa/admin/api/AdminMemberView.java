package com.veloraa.admin.api;

import com.veloraa.org.api.OrgRole;

import java.util.UUID;

/** An org member, with email resolved, for the admin org-detail view. */
public record AdminMemberView(UUID userId, String email, OrgRole role) {
}
