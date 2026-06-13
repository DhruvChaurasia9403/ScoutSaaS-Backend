package com.veloraa.proposal.web;

import com.veloraa.proposal.api.ProposalFacade;
import com.veloraa.proposal.api.PublicProposalView;
import com.veloraa.shared.error.AppException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Public, unauthenticated read of a shared proposal (the link a user sends their client). */
@RestController
@RequestMapping("/api/v1/p")
class PublicProposalController {

    private final ProposalFacade proposals;

    PublicProposalController(ProposalFacade proposals) {
        this.proposals = proposals;
    }

    @GetMapping("/{token}")
    PublicProposalView view(@PathVariable String token) {
        return proposals.getByShareToken(token)
                .orElseThrow(() -> AppException.notFound("This proposal link is invalid or has expired."));
    }
}
