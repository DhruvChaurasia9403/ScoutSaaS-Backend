package com.veloraa.acquisition.web;

import com.veloraa.acquisition.api.AcquisitionFacade;
import com.veloraa.acquisition.api.InboxThreadView;
import com.veloraa.auth.api.AuthPrincipal;
import com.veloraa.org.api.OrgAccessFacade;
import com.veloraa.org.api.OrgRole;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** The org's outbound inbox: every contacted lead's outreach thread, most-recent first. */
@RestController
@RequestMapping("/api/v1/orgs/{orgId}/inbox")
class OutreachInboxController {

    private final AcquisitionFacade acquisition;
    private final OrgAccessFacade orgAccess;

    OutreachInboxController(AcquisitionFacade acquisition, OrgAccessFacade orgAccess) {
        this.acquisition = acquisition;
        this.orgAccess = orgAccess;
    }

    @GetMapping
    List<InboxThreadView> inbox(@PathVariable UUID orgId,
                                @AuthenticationPrincipal AuthPrincipal principal) {
        orgAccess.require(orgId, principal.userId(), OrgRole.MEMBER);
        return acquisition.listInbox(orgId);
    }
}
