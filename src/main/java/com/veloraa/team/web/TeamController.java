package com.veloraa.team.web;

import com.veloraa.auth.api.AuthPrincipal;
import com.veloraa.org.api.OrgAccessFacade;
import com.veloraa.org.api.OrgRole;
import com.veloraa.team.api.AcceptInviteView;
import com.veloraa.team.api.InviteResult;
import com.veloraa.team.api.TeamFacade;
import com.veloraa.team.api.TeamView;
import jakarta.validation.constraints.NotBlank;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * Team management: view/invite/revoke/remove on an org (membership-gated; mutations require ADMIN,
 * enforced in {@link TeamFacade}), plus the authenticated invite-accept used by the email link.
 */
@RestController
@RequestMapping("/api/v1")
class TeamController {

    private final TeamFacade team;
    private final OrgAccessFacade orgAccess;

    TeamController(TeamFacade team, OrgAccessFacade orgAccess) {
        this.team = team;
        this.orgAccess = orgAccess;
    }

    @GetMapping("/orgs/{orgId}/team")
    TeamView team(@PathVariable UUID orgId, @AuthenticationPrincipal AuthPrincipal principal) {
        orgAccess.require(orgId, principal.userId(), OrgRole.MEMBER);
        return team.view(orgId);
    }

    @PostMapping("/orgs/{orgId}/team/invites")
    InviteResult invite(@PathVariable UUID orgId, @RequestBody InviteRequest body,
                        @AuthenticationPrincipal AuthPrincipal principal) {
        return team.invite(orgId, principal.userId(), body.email(), body.role());
    }

    /** Re-issue a pending invite's shareable link (rotates the token). */
    @PostMapping("/orgs/{orgId}/team/invites/{inviteId}/link")
    java.util.Map<String, String> reissueInvite(@PathVariable UUID orgId, @PathVariable UUID inviteId,
                                                @AuthenticationPrincipal AuthPrincipal principal) {
        return java.util.Map.of("token", team.reissueInviteLink(orgId, principal.userId(), inviteId));
    }

    @DeleteMapping("/orgs/{orgId}/team/invites/{inviteId}")
    TeamView revokeInvite(@PathVariable UUID orgId, @PathVariable UUID inviteId,
                          @AuthenticationPrincipal AuthPrincipal principal) {
        return team.revokeInvite(orgId, principal.userId(), inviteId);
    }

    @DeleteMapping("/orgs/{orgId}/team/members/{userId}")
    TeamView removeMember(@PathVariable UUID orgId, @PathVariable UUID userId,
                          @AuthenticationPrincipal AuthPrincipal principal) {
        return team.removeMember(orgId, principal.userId(), userId);
    }

    @PatchMapping("/orgs/{orgId}/workspace")
    TeamView rename(@PathVariable UUID orgId, @RequestBody RenameRequest body,
                    @AuthenticationPrincipal AuthPrincipal principal) {
        return team.renameWorkspace(orgId, principal.userId(), body.name());
    }

    @PatchMapping("/orgs/{orgId}/team/members/{userId}/role")
    TeamView changeRole(@PathVariable UUID orgId, @PathVariable UUID userId,
                        @RequestBody RoleRequest body, @AuthenticationPrincipal AuthPrincipal principal) {
        return team.changeRole(orgId, principal.userId(), userId, body.role());
    }

    @PatchMapping("/orgs/{orgId}/team/members/{userId}/name")
    TeamView setMemberName(@PathVariable UUID orgId, @PathVariable UUID userId,
                           @RequestBody NameRequest body, @AuthenticationPrincipal AuthPrincipal principal) {
        return team.setMemberName(orgId, principal.userId(), userId, body.name());
    }

    /** Push an in-app notification to a member ({@code userId} present) or the whole team (null). */
    @PostMapping("/orgs/{orgId}/team/notify")
    java.util.Map<String, Integer> notify(@PathVariable UUID orgId, @RequestBody NotifyRequest body,
                                          @AuthenticationPrincipal AuthPrincipal principal) {
        int sent = team.notifyTeam(orgId, principal.userId(), body.userId(), body.title(), body.message());
        return java.util.Map.of("notified", sent);
    }

    @PostMapping("/orgs/{orgId}/team/leave")
    void leave(@PathVariable UUID orgId, @AuthenticationPrincipal AuthPrincipal principal) {
        team.leave(orgId, principal.userId());
    }

    /** Accept an invite as the signed-in user (token from the email link). */
    @PostMapping("/team/invites/accept")
    AcceptInviteView accept(@RequestBody AcceptRequest body, @AuthenticationPrincipal AuthPrincipal principal) {
        return team.accept(body.token(), principal.userId(), principal.email());
    }

    record InviteRequest(@NotBlank String email, String role) {
    }

    record AcceptRequest(@NotBlank String token) {
    }

    record RenameRequest(@NotBlank String name) {
    }

    record RoleRequest(@NotBlank String role) {
    }

    record NameRequest(String name) {
    }

    record NotifyRequest(UUID userId, @NotBlank String title, String message) {
    }
}
