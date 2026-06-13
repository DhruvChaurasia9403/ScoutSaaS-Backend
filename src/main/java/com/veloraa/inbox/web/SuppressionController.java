package com.veloraa.inbox.web;

import com.veloraa.auth.api.AuthPrincipal;
import com.veloraa.inbox.api.SuppressionFacade;
import com.veloraa.inbox.api.SuppressionView;
import com.veloraa.org.api.OrgAccessFacade;
import com.veloraa.org.api.OrgRole;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** Manage the org's do-not-email (suppression) list. */
@RestController
@RequestMapping("/api/v1/orgs/{orgId}/suppressions")
class SuppressionController {

    private final SuppressionFacade suppressions;
    private final OrgAccessFacade orgAccess;

    SuppressionController(SuppressionFacade suppressions, OrgAccessFacade orgAccess) {
        this.suppressions = suppressions;
        this.orgAccess = orgAccess;
    }

    @GetMapping
    List<SuppressionView> list(@PathVariable UUID orgId, @AuthenticationPrincipal AuthPrincipal principal) {
        orgAccess.require(orgId, principal.userId(), OrgRole.MEMBER);
        return suppressions.list(orgId);
    }

    @PostMapping
    SuppressionView add(@PathVariable UUID orgId,
                        @Valid @RequestBody SuppressRequest request,
                        @AuthenticationPrincipal AuthPrincipal principal) {
        orgAccess.require(orgId, principal.userId(), OrgRole.MEMBER);
        return suppressions.suppress(orgId, request.email(), request.reason());
    }

    record SuppressRequest(@NotBlank String email, String reason) {
    }
}
