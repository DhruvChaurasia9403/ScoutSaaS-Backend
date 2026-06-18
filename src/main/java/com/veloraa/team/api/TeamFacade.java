package com.veloraa.team.api;

import java.util.UUID;

/**
 * Team management for an organization: view members + pending invites, invite teammates
 * (bounded by the plan's seat count), revoke invites, remove members, and accept an invite.
 */
public interface TeamFacade {

    /** Members + pending invites + seat usage for the org (any member may view). */
    TeamView view(UUID organizationId);

    /** Invite an email to join the org in {@code role}; enforces the plan's seat limit. ADMIN+. */
    TeamView invite(UUID organizationId, UUID actorUserId, String email, String role);

    /** Revoke an outstanding invite. ADMIN+. */
    TeamView revokeInvite(UUID organizationId, UUID actorUserId, UUID inviteId);

    /** Remove a member from the org (never the owner). ADMIN+. */
    TeamView removeMember(UUID organizationId, UUID actorUserId, UUID targetUserId);

    /** Accept an invite as the signed-in user (token from the email link). */
    AcceptInviteView accept(String rawToken, UUID userId, String userEmail);
}
