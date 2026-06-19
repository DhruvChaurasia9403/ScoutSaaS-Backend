package com.veloraa.crm.api;

import com.veloraa.discovery.api.LeadStage;
import com.veloraa.discovery.api.LeadView;

import java.util.List;
import java.util.UUID;

/** Pipeline transitions, notes, and the activity timeline for a lead. */
public interface CrmFacade {

    /**
     * Move a lead to a new pipeline stage, validating the transition. Records a
     * timeline activity. Returns the updated lead. Throws {@code CONFLICT} for an
     * illegal transition.
     */
    LeadView changeStage(UUID organizationId, UUID orgLeadId, LeadStage newStage, UUID actorUserId);

    /**
     * System-driven, forward-only stage advance (e.g. on send / reply / proposal sent).
     * No-op if the lead is already at or past {@code target}, or is in a terminal stage
     * (WON/LOST). Skips single-step validation and never regresses a lead. Idempotent.
     */
    void autoAdvance(UUID organizationId, UUID orgLeadId, LeadStage target, UUID actorUserId, String reason);

    NoteView addNote(UUID organizationId, UUID orgLeadId, String body, UUID authorUserId);

    List<NoteView> listNotes(UUID organizationId, UUID orgLeadId);

    List<ActivityView> timeline(UUID organizationId, UUID orgLeadId);

    /** Record a system-detected reply on the lead's timeline (no acting user). */
    void recordReply(UUID organizationId, UUID orgLeadId, String summary);

    /**
     * Record a system-detected hard bounce on the lead's timeline (no acting user). Unlike a reply,
     * a bounce does NOT advance the pipeline — the message never reached anyone.
     */
    void recordBounce(UUID organizationId, UUID orgLeadId, String summary);
}
