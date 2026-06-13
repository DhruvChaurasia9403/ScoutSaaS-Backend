package com.veloraa.followup.web;

import com.veloraa.auth.api.AuthPrincipal;
import com.veloraa.followup.api.FollowupFacade;
import com.veloraa.followup.api.SequenceView;
import com.veloraa.org.api.OrgAccessFacade;
import com.veloraa.org.api.OrgRole;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** Start, inspect, and cancel a lead's follow-up sequence. */
@RestController
@RequestMapping("/api/v1/orgs/{orgId}/leads/{orgLeadId}/followups")
class FollowupController {

    private final FollowupFacade followups;
    private final OrgAccessFacade orgAccess;

    FollowupController(FollowupFacade followups, OrgAccessFacade orgAccess) {
        this.followups = followups;
        this.orgAccess = orgAccess;
    }

    @PostMapping
    SequenceView start(@PathVariable UUID orgId,
                       @PathVariable UUID orgLeadId,
                       @AuthenticationPrincipal AuthPrincipal principal) {
        orgAccess.require(orgId, principal.userId(), OrgRole.MEMBER);
        return followups.startSequence(orgId, orgLeadId, principal.userId());
    }

    @GetMapping
    ResponseEntity<SequenceView> get(@PathVariable UUID orgId,
                                     @PathVariable UUID orgLeadId,
                                     @AuthenticationPrincipal AuthPrincipal principal) {
        orgAccess.require(orgId, principal.userId(), OrgRole.MEMBER);
        return followups.getSequence(orgId, orgLeadId)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    @PostMapping("/cancel")
    ResponseEntity<Void> cancel(@PathVariable UUID orgId,
                                @PathVariable UUID orgLeadId,
                                @AuthenticationPrincipal AuthPrincipal principal) {
        orgAccess.require(orgId, principal.userId(), OrgRole.MEMBER);
        followups.cancelForLead(orgId, orgLeadId, "manual");
        return ResponseEntity.noContent().build();
    }
}
