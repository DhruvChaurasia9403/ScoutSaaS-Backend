package com.veloraa.proposal.api;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * AI-generated, client-ready proposals grounded in the lead's audit. Generation is
 * credit-gated (hold 1, capture on success, refund on failure) like analysis and
 * outreach. Proposals are editable, priced by the user, and shareable via a public
 * token.
 */
public interface ProposalFacade {

    /** Draft a proposal from the lead's latest analysis. Costs 1 credit. */
    ProposalView generate(UUID organizationId, UUID orgLeadId, UUID actorUserId);

    List<ProposalView> list(UUID organizationId, UUID orgLeadId);

    /** Edit the title, body, and price of a draft. */
    ProposalView update(UUID organizationId, UUID proposalId, String title,
                        ProposalContent content, long priceMinor, String currency);

    /** Mint a share token (if needed) and mark the proposal SENT. */
    ProposalView share(UUID organizationId, UUID proposalId);

    /** Track the outcome (ACCEPTED / DECLINED / back to DRAFT/SENT). */
    ProposalView setStatus(UUID organizationId, UUID proposalId, ProposalStatus status);

    /** Public read by share token (for the client-facing viewer). */
    Optional<PublicProposalView> getByShareToken(String shareToken);

    /** Proposal rollup for the org (for analytics). */
    ProposalStats proposalStats(UUID organizationId);
}
