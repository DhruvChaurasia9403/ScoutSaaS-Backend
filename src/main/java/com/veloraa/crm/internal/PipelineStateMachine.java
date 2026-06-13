package com.veloraa.crm.internal;

import com.veloraa.discovery.api.LeadStage;
import com.veloraa.shared.error.AppException;

import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/** Legal pipeline transitions. The linear funnel plus "mark lost" and "reopen". */
final class PipelineStateMachine {

    private static final Map<LeadStage, Set<LeadStage>> ALLOWED = Map.of(
            LeadStage.NEW, EnumSet.of(LeadStage.CONTACTED, LeadStage.LOST),
            LeadStage.CONTACTED, EnumSet.of(LeadStage.QUALIFIED, LeadStage.LOST),
            LeadStage.QUALIFIED, EnumSet.of(LeadStage.PROPOSAL_SENT, LeadStage.LOST),
            LeadStage.PROPOSAL_SENT, EnumSet.of(LeadStage.WON, LeadStage.LOST),
            LeadStage.WON, EnumSet.noneOf(LeadStage.class),
            LeadStage.LOST, EnumSet.of(LeadStage.NEW));

    private PipelineStateMachine() {
    }

    static void validate(LeadStage from, LeadStage to) {
        if (from == to) {
            throw AppException.validation("Lead is already in stage " + to + ".");
        }
        if (!ALLOWED.getOrDefault(from, Set.of()).contains(to)) {
            throw AppException.conflict("Illegal pipeline transition: " + from + " -> " + to + ".");
        }
    }
}
