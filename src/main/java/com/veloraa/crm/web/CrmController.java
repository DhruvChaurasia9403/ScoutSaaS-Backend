package com.veloraa.crm.web;

import com.veloraa.auth.api.AuthPrincipal;
import com.veloraa.crm.api.ActivityView;
import com.veloraa.crm.api.CrmFacade;
import com.veloraa.crm.api.NoteView;
import com.veloraa.discovery.api.LeadStage;
import com.veloraa.discovery.api.LeadView;
import com.veloraa.org.api.OrgAccessFacade;
import com.veloraa.org.api.OrgRole;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** CRM: pipeline transitions, notes, and the activity timeline for a lead. */
@RestController
@RequestMapping("/api/v1/orgs/{orgId}/leads/{orgLeadId}")
class CrmController {

    private final CrmFacade crm;
    private final OrgAccessFacade orgAccess;

    CrmController(CrmFacade crm, OrgAccessFacade orgAccess) {
        this.crm = crm;
        this.orgAccess = orgAccess;
    }

    @PatchMapping("/stage")
    LeadView changeStage(@PathVariable UUID orgId,
                         @PathVariable UUID orgLeadId,
                         @Valid @RequestBody StageRequest request,
                         @AuthenticationPrincipal AuthPrincipal principal) {
        orgAccess.require(orgId, principal.userId(), OrgRole.MEMBER);
        return crm.changeStage(orgId, orgLeadId, request.stage(), principal.userId());
    }

    @PostMapping("/notes")
    NoteView addNote(@PathVariable UUID orgId,
                     @PathVariable UUID orgLeadId,
                     @Valid @RequestBody NoteRequest request,
                     @AuthenticationPrincipal AuthPrincipal principal) {
        orgAccess.require(orgId, principal.userId(), OrgRole.MEMBER);
        return crm.addNote(orgId, orgLeadId, request.body(), principal.userId());
    }

    @GetMapping("/notes")
    List<NoteView> notes(@PathVariable UUID orgId,
                         @PathVariable UUID orgLeadId,
                         @AuthenticationPrincipal AuthPrincipal principal) {
        orgAccess.require(orgId, principal.userId(), OrgRole.MEMBER);
        return crm.listNotes(orgId, orgLeadId);
    }

    @GetMapping("/timeline")
    List<ActivityView> timeline(@PathVariable UUID orgId,
                                @PathVariable UUID orgLeadId,
                                @AuthenticationPrincipal AuthPrincipal principal) {
        orgAccess.require(orgId, principal.userId(), OrgRole.MEMBER);
        return crm.timeline(orgId, orgLeadId);
    }

    record StageRequest(@NotNull LeadStage stage) {
    }

    record NoteRequest(@NotBlank String body) {
    }
}
