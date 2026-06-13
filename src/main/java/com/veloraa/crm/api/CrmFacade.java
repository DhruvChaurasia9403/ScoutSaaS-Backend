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

    NoteView addNote(UUID organizationId, UUID orgLeadId, String body, UUID authorUserId);

    List<NoteView> listNotes(UUID organizationId, UUID orgLeadId);

    List<ActivityView> timeline(UUID organizationId, UUID orgLeadId);

    /** Record a system-detected reply on the lead's timeline (no acting user). */
    void recordReply(UUID organizationId, UUID orgLeadId, String summary);
}
