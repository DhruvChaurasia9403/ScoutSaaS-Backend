package com.veloraa.credit.web;

import com.veloraa.auth.api.AuthPrincipal;
import com.veloraa.credit.api.CreditFacade;
import com.veloraa.org.api.OrgAccessFacade;
import com.veloraa.org.api.OrgRole;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.UUID;

/** Read the organization's spendable credit balance. */
@RestController
@RequestMapping("/api/v1/orgs/{orgId}/credits")
class CreditController {

    private final CreditFacade credit;
    private final OrgAccessFacade orgAccess;

    CreditController(CreditFacade credit, OrgAccessFacade orgAccess) {
        this.credit = credit;
        this.orgAccess = orgAccess;
    }

    @GetMapping
    Map<String, Integer> balance(@PathVariable UUID orgId,
                                 @AuthenticationPrincipal AuthPrincipal principal) {
        orgAccess.require(orgId, principal.userId(), OrgRole.MEMBER);
        return Map.of("balance", credit.balance(orgId));
    }
}
