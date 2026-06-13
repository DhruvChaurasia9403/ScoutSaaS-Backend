package com.veloraa.proposal.api;

import java.util.List;

/** The body of a proposal (persisted as JSON, edited by the user, shown to the client). */
public record ProposalContent(
        String summary,
        List<String> problems,
        List<ScopeItem> scope,
        List<String> deliverables,
        String timeline) {

    /** One line item of proposed work. */
    public record ScopeItem(String title, String detail) {
    }
}
