package com.veloraa.team.internal;

import com.veloraa.auth.api.UserDirectoryFacade;
import com.veloraa.mail.api.NotificationFacade;
import com.veloraa.org.api.OrgAccessFacade;
import com.veloraa.org.api.OrgFacade;
import com.veloraa.org.api.OrgMemberView;
import com.veloraa.org.api.OrgRole;
import com.veloraa.shared.error.AppException;
import com.veloraa.subscription.api.SubscriptionFacade;
import com.veloraa.team.api.AcceptInviteView;
import com.veloraa.team.api.TeamFacade;
import com.veloraa.team.api.TeamInviteView;
import com.veloraa.team.api.TeamMemberView;
import com.veloraa.team.api.TeamView;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Team management: invites are seat-limited by the org's plan, sent by email with a hashed
 * token, and accepted by the signed-in invitee. Composes org + subscription + user-directory +
 * mail (a top-level module, so org stays free of upward dependencies — no cycle with the
 * subscription→org renewal-reminder edge).
 */
@Service
class TeamService implements TeamFacade {

    private static final String TOKEN_PREFIX = "vlr_inv_";
    private static final long INVITE_TTL_DAYS = 7;

    private final OrgFacade orgs;
    private final OrgAccessFacade orgAccess;
    private final SubscriptionFacade subscriptions;
    private final UserDirectoryFacade users;
    private final NotificationFacade notifications;
    private final OrgInviteRepository invites;
    private final com.veloraa.alerts.api.AlertFacade alerts;
    private final SecureRandom random = new SecureRandom();

    TeamService(OrgFacade orgs, OrgAccessFacade orgAccess, SubscriptionFacade subscriptions,
                UserDirectoryFacade users, NotificationFacade notifications, OrgInviteRepository invites,
                com.veloraa.alerts.api.AlertFacade alerts) {
        this.orgs = orgs;
        this.orgAccess = orgAccess;
        this.subscriptions = subscriptions;
        this.users = users;
        this.notifications = notifications;
        this.invites = invites;
        this.alerts = alerts;
    }

    @Override
    @Transactional(readOnly = true)
    public TeamView view(UUID organizationId) {
        Instant now = Instant.now();
        List<OrgMemberView> members = orgs.membersOf(organizationId);
        Map<UUID, String> emails = users.emailsByIds(members.stream().map(OrgMemberView::userId).toList());
        List<TeamMemberView> memberViews = members.stream()
                .map(m -> new TeamMemberView(m.userId(), emails.getOrDefault(m.userId(), "—"),
                        m.role().name(), m.role() == OrgRole.OWNER))
                .toList();

        List<TeamInviteView> inviteViews = invites
                .findByOrganizationIdAndAcceptedAtIsNullOrderByCreatedAtDesc(organizationId).stream()
                .filter(i -> i.isPending(now)) // hide expired
                .map(i -> new TeamInviteView(i.getId(), i.getEmail(), i.getRole().name(), i.getCreatedAt(), i.getExpiresAt()))
                .toList();

        int seatsTotal = subscriptions.seats(organizationId);
        int seatsUsed = memberViews.size() + inviteViews.size();
        return new TeamView(seatsUsed, seatsTotal, memberViews, inviteViews);
    }

    @Override
    @Transactional
    public com.veloraa.team.api.InviteResult invite(UUID organizationId, UUID actorUserId, String rawEmail, String roleName) {
        orgAccess.require(organizationId, actorUserId, OrgRole.ADMIN);
        String email = normalizeEmail(rawEmail);
        if (email == null) {
            throw AppException.validation("Enter a valid email address to invite.");
        }
        OrgRole role = parseInviteRole(roleName);

        // If that email already belongs to a member of this org, there's nothing to invite.
        Optional<UUID> existingUser = users.findIdByEmail(email);
        if (existingUser.isPresent() && isMember(organizationId, existingUser.get())) {
            throw AppException.conflict("That person is already a member of this organization.");
        }

        // Re-inviting refreshes: drop any prior un-accepted invite to this email (also clears the
        // partial unique index) and flush so the new insert can't collide with it.
        Instant now = Instant.now();
        List<OrgInvite> pending = invites.findByOrganizationIdAndAcceptedAtIsNullOrderByCreatedAtDesc(organizationId);
        List<OrgInvite> sameEmail = pending.stream().filter(i -> i.getEmail().equalsIgnoreCase(email)).toList();
        if (!sameEmail.isEmpty()) {
            invites.deleteAll(sameEmail);
            invites.flush();
        }

        // Seat check: current members + still-live invites (excluding the ones we just dropped).
        long livePending = pending.stream()
                .filter(i -> !i.getEmail().equalsIgnoreCase(email))
                .filter(i -> i.isPending(now))
                .count();
        int seats = subscriptions.seats(organizationId);
        if (orgs.memberCount(organizationId) + livePending >= seats) {
            throw AppException.conflict("Your plan includes " + seats + " seat" + (seats == 1 ? "" : "s")
                    + " and they're all used. Remove a member or upgrade your plan to invite more.");
        }

        String raw = TOKEN_PREFIX + randomToken();
        invites.save(new OrgInvite(organizationId, email, role, sha256(raw), actorUserId,
                now.plus(INVITE_TTL_DAYS, ChronoUnit.DAYS)));

        String orgName = orgs.getOrganization(organizationId).map(o -> o.name()).orElse("your team");
        String inviterName = users.findContact(actorUserId).map(UserDirectoryFacade.UserContact::name).orElse(null);
        notifications.sendTeamInvite(email, inviterName, orgName, raw);
        // Also hand the raw token back so the inviter can copy + share the link directly — invite email
        // delivery isn't guaranteed (e.g. sandbox mail), so the link is the reliable path.
        return new com.veloraa.team.api.InviteResult(view(organizationId), raw);
    }

    @Override
    @Transactional
    public TeamView revokeInvite(UUID organizationId, UUID actorUserId, UUID inviteId) {
        orgAccess.require(organizationId, actorUserId, OrgRole.ADMIN);
        invites.findByIdAndOrganizationId(inviteId, organizationId).ifPresent(invites::delete);
        return view(organizationId);
    }

    @Override
    @Transactional
    public String reissueInviteLink(UUID organizationId, UUID actorUserId, UUID inviteId) {
        orgAccess.require(organizationId, actorUserId, OrgRole.ADMIN);
        OrgInvite invite = invites.findByIdAndOrganizationId(inviteId, organizationId)
                .orElseThrow(() -> AppException.notFound("Invite not found."));
        String raw = TOKEN_PREFIX + randomToken();
        invite.reissue(sha256(raw), Instant.now().plus(INVITE_TTL_DAYS, ChronoUnit.DAYS));
        return raw;
    }

    @Override
    @Transactional
    public TeamView removeMember(UUID organizationId, UUID actorUserId, UUID targetUserId) {
        orgAccess.require(organizationId, actorUserId, OrgRole.ADMIN);
        orgs.removeMember(organizationId, targetUserId); // refuses to remove the OWNER
        return view(organizationId);
    }

    @Override
    @Transactional
    public TeamView renameWorkspace(UUID organizationId, UUID actorUserId, String name) {
        orgAccess.require(organizationId, actorUserId, OrgRole.ADMIN);
        orgs.rename(organizationId, name);
        return view(organizationId);
    }

    @Override
    @Transactional
    public TeamView changeRole(UUID organizationId, UUID actorUserId, UUID targetUserId, String roleName) {
        orgAccess.require(organizationId, actorUserId, OrgRole.OWNER); // only the owner reshapes roles
        OrgRole newRole = parseInviteRole(roleName);
        orgs.changeMemberRole(organizationId, targetUserId, newRole); // MEMBER or ADMIN only
        String orgName = orgs.getOrganization(organizationId).map(o -> o.name()).orElse("your workspace");
        alerts.toUser(targetUserId, organizationId, com.veloraa.alerts.api.AlertCategory.TEAM,
                com.veloraa.alerts.api.AlertSeverity.INFO, "ROLE_CHANGED",
                "Your role changed", "You're now " + newRole.name() + " in " + orgName + ".", "/settings");
        return view(organizationId);
    }

    @Override
    @Transactional
    public TeamView setMemberName(UUID organizationId, UUID actorUserId, UUID targetUserId, String displayName) {
        orgAccess.require(organizationId, actorUserId, OrgRole.ADMIN);
        orgs.setMemberDisplayName(organizationId, targetUserId, displayName);
        return view(organizationId);
    }

    @Override
    @Transactional
    public int notifyTeam(UUID organizationId, UUID actorUserId, UUID targetUserId, String title, String message) {
        orgAccess.require(organizationId, actorUserId, OrgRole.ADMIN);
        if (title == null || title.isBlank()) {
            throw AppException.validation("A title is required.");
        }
        String safeTitle = title.strip();
        String safeBody = message == null ? null : message.strip();
        if (targetUserId != null) {
            alerts.toUser(targetUserId, organizationId, com.veloraa.alerts.api.AlertCategory.TEAM,
                    com.veloraa.alerts.api.AlertSeverity.INFO, "TEAM_MESSAGE", safeTitle, safeBody, null);
            return 1;
        }
        // Broadcast to everyone except the sender.
        int count = 0;
        for (var member : orgs.membersOf(organizationId)) {
            if (!member.userId().equals(actorUserId)) {
                count++;
            }
        }
        alerts.toOrgMembers(organizationId, actorUserId, com.veloraa.alerts.api.AlertCategory.TEAM,
                com.veloraa.alerts.api.AlertSeverity.INFO, "TEAM_MESSAGE", safeTitle, safeBody, null);
        return count;
    }

    @Override
    @Transactional
    public void leave(UUID organizationId, UUID userId) {
        // Self-service: anyone can remove themselves; removeMember refuses the OWNER.
        orgs.removeMember(organizationId, userId);
    }

    @Override
    @Transactional
    public AcceptInviteView accept(String rawToken, UUID userId, String userEmail) {
        if (rawToken == null || !rawToken.startsWith(TOKEN_PREFIX)) {
            throw AppException.notFound("This invitation link is invalid.");
        }
        OrgInvite invite = invites.findByTokenHash(sha256(rawToken))
                .orElseThrow(() -> AppException.notFound("This invitation link is invalid."));
        Instant now = Instant.now();
        if (!invite.isPending(now)) {
            throw AppException.validation("This invitation has expired or was already used.");
        }
        // The invite is addressed to a specific email — the accepter must be signed in as that person.
        if (userEmail == null || !invite.getEmail().equalsIgnoreCase(userEmail.trim())) {
            throw AppException.forbidden("This invitation was sent to " + invite.getEmail()
                    + ". Sign in with that email to accept it.");
        }
        UUID organizationId = invite.getOrganizationId();
        if (!isMember(organizationId, userId)) {
            if (orgs.memberCount(organizationId) >= subscriptions.seats(organizationId)) {
                throw AppException.conflict("This team is full on its current plan. Ask the owner to free a seat or upgrade.");
            }
            orgs.addMember(organizationId, userId, invite.getRole());
        }
        invite.markAccepted(now);
        String orgName = orgs.getOrganization(organizationId).map(o -> o.name()).orElse("the team");
        // Tell the existing team a new member joined (not the joiner themselves).
        alerts.toOrgMembers(organizationId, userId, com.veloraa.alerts.api.AlertCategory.TEAM,
                com.veloraa.alerts.api.AlertSeverity.SUCCESS, "MEMBER_JOINED",
                "New teammate", userEmail + " joined " + orgName + ".", "/settings");
        return new AcceptInviteView(organizationId, orgName, invite.getRole().name());
    }

    // ---- helpers --------------------------------------------------------------

    private boolean isMember(UUID organizationId, UUID userId) {
        return orgs.membersOf(organizationId).stream().anyMatch(m -> m.userId().equals(userId));
    }

    /** Invites may only grant MEMBER or ADMIN — never OWNER. */
    private static OrgRole parseInviteRole(String roleName) {
        return "ADMIN".equalsIgnoreCase(roleName) ? OrgRole.ADMIN : OrgRole.MEMBER;
    }

    private static String normalizeEmail(String email) {
        if (email == null) {
            return null;
        }
        String trimmed = email.trim().toLowerCase(Locale.ROOT);
        // Deliberately minimal: a single @ with non-empty local + domain-with-dot.
        return trimmed.matches("[^@\\s]+@[^@\\s]+\\.[^@\\s]+") ? trimmed : null;
    }

    private String randomToken() {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String sha256(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }
}
