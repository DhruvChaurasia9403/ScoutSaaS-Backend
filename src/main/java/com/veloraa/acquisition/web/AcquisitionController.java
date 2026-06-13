package com.veloraa.acquisition.web;

import com.veloraa.acquisition.api.AcquisitionFacade;
import com.veloraa.acquisition.api.OutreachChannel;
import com.veloraa.acquisition.api.OutreachView;
import com.veloraa.auth.api.AuthPrincipal;
import com.veloraa.org.api.OrgAccessFacade;
import com.veloraa.org.api.OrgRole;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** Outreach drafts for a lead (generate / list / edit). Generation costs 1 credit. */
@RestController
@RequestMapping("/api/v1/orgs/{orgId}/leads/{orgLeadId}")
class AcquisitionController {

    private final AcquisitionFacade acquisition;
    private final OrgAccessFacade orgAccess;

    AcquisitionController(AcquisitionFacade acquisition, OrgAccessFacade orgAccess) {
        this.acquisition = acquisition;
        this.orgAccess = orgAccess;
    }

    @PostMapping("/outreach")
    OutreachView generate(@PathVariable UUID orgId,
                          @PathVariable UUID orgLeadId,
                          @Valid @RequestBody GenerateRequest request,
                          @AuthenticationPrincipal AuthPrincipal principal) {
        orgAccess.require(orgId, principal.userId(), OrgRole.MEMBER);
        return acquisition.generate(orgId, orgLeadId, request.channel(), principal.userId());
    }

    @GetMapping("/outreach")
    List<OutreachView> list(@PathVariable UUID orgId,
                            @PathVariable UUID orgLeadId,
                            @AuthenticationPrincipal AuthPrincipal principal) {
        orgAccess.require(orgId, principal.userId(), OrgRole.MEMBER);
        return acquisition.list(orgId, orgLeadId);
    }

    @PutMapping("/outreach/{messageId}")
    OutreachView update(@PathVariable UUID orgId,
                        @PathVariable UUID orgLeadId,
                        @PathVariable UUID messageId,
                        @Valid @RequestBody UpdateRequest request,
                        @AuthenticationPrincipal AuthPrincipal principal) {
        orgAccess.require(orgId, principal.userId(), OrgRole.MEMBER);
        return acquisition.update(orgId, messageId, request.subject(), request.body());
    }

    @PostMapping("/send")
    OutreachView send(@PathVariable UUID orgId,
                      @PathVariable UUID orgLeadId,
                      @Valid @RequestBody SendRequest request,
                      @AuthenticationPrincipal AuthPrincipal principal) {
        orgAccess.require(orgId, principal.userId(), OrgRole.MEMBER);
        return acquisition.send(orgId, orgLeadId, request.messageId(), principal.userId());
    }

    record GenerateRequest(@NotNull OutreachChannel channel) {
    }

    record UpdateRequest(String subject, @NotBlank String body) {
    }

    record SendRequest(@NotNull UUID messageId) {
    }
}
