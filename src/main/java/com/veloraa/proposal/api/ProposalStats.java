package com.veloraa.proposal.api;

/** Proposal rollup for an org: total drafted, how many were sent, and how many accepted. */
public record ProposalStats(long total, long sent, long accepted) {
}
