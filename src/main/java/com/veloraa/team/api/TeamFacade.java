package com.veloraa.team.api;

import java.util.UUID;

/**
 * Team management for an organization: view members + pending invites, invite teammates
 * (bounded by the plan's seat count), revoke invites, remove members, and accept an invite.
 */
public interface TeamFacade {

    /** Members + pending invites + seat usage for the org (any member may view). */
    TeamView view(UUID organizationId);

    /**
     * Invite an email to join the org in {@code role}; enforces the plan's seat limit. ADMIN+.
     * Returns the refreshed team + the raw invite token so the UI can offer a shareable link.
     */
    InviteResult invite(UUID organizationId, UUID actorUserId, String email, String role);

    /** Revoke an outstanding invite. ADMIN+. */
    TeamView revokeInvite(UUID organizationId, UUID actorUserId, UUID inviteId);

    /**
     * Re-issue a pending invite's link: rotate its token + extend expiry, returning the fresh raw
     * token so the owner can copy + share it directly. The previous link stops working. ADMIN+.
     */
    String reissueInviteLink(UUID organizationId, UUID actorUserId, UUID inviteId);

    /** Remove a member from the org (never the owner). ADMIN+. */
    TeamView removeMember(UUID organizationId, UUID actorUserId, UUID targetUserId);

    /** Rename the workspace. ADMIN+. */
    TeamView renameWorkspace(UUID organizationId, UUID actorUserId, String name);

    /** Change a member's role between MEMBER and ADMIN (never the owner). OWNER only. */
    TeamView changeRole(UUID organizationId, UUID actorUserId, UUID targetUserId, String role);

    /** Assign a workspace display name to a member (null/blank clears it). ADMIN+. */
    TeamView setMemberName(UUID organizationId, UUID actorUserId, UUID targetUserId, String displayName);

    /**
     * Push an in-app notification to the team. {@code targetUserId} null = all members; otherwise just
     * that member. ADMIN+. Returns how many recipients were notified.
     */
    int notifyTeam(UUID organizationId, UUID actorUserId, UUID targetUserId, String title, String message);

    /** The signed-in user leaves the org themselves (the owner can't leave their own org). */
    void leave(UUID organizationId, UUID userId);

    /** Accept an invite as the signed-in user (token from the email link). */
    AcceptInviteView accept(String rawToken, UUID userId, String userEmail);
}
