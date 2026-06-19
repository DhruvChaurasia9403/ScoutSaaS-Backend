package com.veloraa.crm.internal;

import com.veloraa.crm.api.ActivityView;
import com.veloraa.crm.api.CrmActivityType;
import com.veloraa.crm.api.CrmFacade;
import com.veloraa.crm.api.NoteView;
import com.veloraa.discovery.api.DiscoveryFacade;
import com.veloraa.discovery.api.LeadStage;
import com.veloraa.discovery.api.LeadView;
import com.veloraa.followup.api.FollowupFacade;
import com.veloraa.shared.error.AppException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
class CrmService implements CrmFacade {

    private final DiscoveryFacade discovery;
    private final CrmNoteRepository notes;
    private final CrmActivityRepository activities;
    private final FollowupFacade followups;

    CrmService(DiscoveryFacade discovery, CrmNoteRepository notes, CrmActivityRepository activities,
               FollowupFacade followups) {
        this.discovery = discovery;
        this.notes = notes;
        this.activities = activities;
        this.followups = followups;
    }

    @Override
    @Transactional
    public LeadView changeStage(UUID organizationId, UUID orgLeadId, LeadStage newStage, UUID actorUserId) {
        LeadView lead = discovery.getLead(organizationId, orgLeadId)
                .orElseThrow(() -> AppException.notFound("Lead not found: " + orgLeadId));
        LeadStage from = lead.stage();
        PipelineStateMachine.validate(from, newStage);

        discovery.updateStage(organizationId, orgLeadId, newStage);
        activities.save(new CrmActivity(organizationId, orgLeadId, CrmActivityType.STAGE_CHANGED,
                actorUserId, "Stage " + from + " -> " + newStage));

        // Leaving the active pipeline cancels any running follow-up sequence.
        if (newStage == LeadStage.WON || newStage == LeadStage.LOST || newStage == LeadStage.QUALIFIED) {
            followups.cancelForLead(organizationId, orgLeadId, "stage:" + newStage);
        }

        return discovery.getLead(organizationId, orgLeadId)
                .orElseThrow(() -> AppException.notFound("Lead not found: " + orgLeadId));
    }

    @Override
    @Transactional
    public NoteView addNote(UUID organizationId, UUID orgLeadId, String body, UUID authorUserId) {
        if (body == null || body.isBlank()) {
            throw AppException.validation("Note body cannot be empty.");
        }
        discovery.getLead(organizationId, orgLeadId)
                .orElseThrow(() -> AppException.notFound("Lead not found: " + orgLeadId));

        CrmNote note = notes.save(new CrmNote(organizationId, orgLeadId, authorUserId, body.strip()));
        activities.save(new CrmActivity(organizationId, orgLeadId, CrmActivityType.NOTE_ADDED,
                authorUserId, "Note added"));
        return toNoteView(note);
    }

    @Override
    @Transactional
    public void recordReply(UUID organizationId, UUID orgLeadId, String summary) {
        activities.save(new CrmActivity(organizationId, orgLeadId, CrmActivityType.REPLY_RECEIVED, null, summary));
        // A reply is a strong qualification signal — seamlessly advance the pipeline.
        autoAdvance(organizationId, orgLeadId, LeadStage.QUALIFIED, null, "reply received");
    }

    @Override
    @Transactional
    public void recordBounce(UUID organizationId, UUID orgLeadId, String summary) {
        // A bounce is the opposite of a reply: just note it on the timeline; never advance the pipeline.
        activities.save(new CrmActivity(organizationId, orgLeadId, CrmActivityType.BOUNCED, null, summary));
    }

    /** Forward-only pipeline rank; LOST is terminal and lives outside this ladder. */
    private static final List<LeadStage> ORDER = List.of(
            LeadStage.NEW, LeadStage.CONTACTED, LeadStage.QUALIFIED, LeadStage.PROPOSAL_SENT, LeadStage.WON);

    @Override
    @Transactional
    public void autoAdvance(UUID organizationId, UUID orgLeadId, LeadStage target, UUID actorUserId, String reason) {
        LeadView lead = discovery.getLead(organizationId, orgLeadId).orElse(null);
        if (lead == null) {
            return;
        }
        LeadStage from = lead.stage();
        if (from == LeadStage.WON || from == LeadStage.LOST) {
            return; // terminal — never auto-move a closed lead
        }
        int cur = ORDER.indexOf(from), tgt = ORDER.indexOf(target);
        if (tgt < 0 || tgt <= cur) {
            return; // only ever move forward (idempotent / no regressions)
        }
        discovery.updateStage(organizationId, orgLeadId, target);
        activities.save(new CrmActivity(organizationId, orgLeadId, CrmActivityType.STAGE_CHANGED, actorUserId,
                "Auto: " + from + " -> " + target + (reason != null ? " (" + reason + ")" : "")));
        // Entering QUALIFIED/WON ends any running cold sequence (mirrors changeStage).
        if (target == LeadStage.QUALIFIED || target == LeadStage.WON) {
            followups.cancelForLead(organizationId, orgLeadId, "stage:" + target);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public List<NoteView> listNotes(UUID organizationId, UUID orgLeadId) {
        return notes.findByOrganizationIdAndOrgLeadIdOrderByCreatedAtDesc(organizationId, orgLeadId)
                .stream().map(CrmService::toNoteView).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<ActivityView> timeline(UUID organizationId, UUID orgLeadId) {
        return activities.findByOrganizationIdAndOrgLeadIdOrderByCreatedAtDesc(organizationId, orgLeadId)
                .stream()
                .map(a -> new ActivityView(a.getId(), a.getType(), a.getSummary(), a.getActorUserId(), a.getCreatedAt()))
                .toList();
    }

    private static NoteView toNoteView(CrmNote note) {
        return new NoteView(note.getId(), note.getBody(), note.getAuthorUserId(), note.getCreatedAt());
    }
}
