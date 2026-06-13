package com.veloraa.proposal.api;

/** A proposal as the prospective client sees it on the public share link (no internal ids). */
public record PublicProposalView(
        String title,
        ProposalContent content,
        long priceMinor,
        String currency,
        ProposalStatus status) {
}
