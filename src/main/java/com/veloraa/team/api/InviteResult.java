package com.veloraa.team.api;

/**
 * Result of creating an invite: the refreshed team state plus the raw, single-use invite token.
 * The token lets the UI show a shareable "copy invite link" — essential when transactional email
 * isn't deliverable yet (e.g. the mail provider is in sandbox), so owners can share the link directly.
 * It is only ever returned to the inviter at creation time (only the hash is stored).
 */
public record InviteResult(TeamView team, String token) {
}
