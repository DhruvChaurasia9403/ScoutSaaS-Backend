package com.veloraa.acquisition.api;

import java.util.List;
import java.util.UUID;

/** Public entry point for generating and editing outreach drafts. */
public interface AcquisitionFacade {

    /**
     * Generate an outreach draft for a lead on the given channel, grounded in its
     * latest analysis. Costs 1 credit (held, captured on success, refunded on
     * failure). Throws {@code VALIDATION_ERROR} if the lead has not been analyzed.
     */
    OutreachView generate(UUID organizationId, UUID orgLeadId, OutreachChannel channel, UUID actorUserId);

    /** All drafts for a lead, newest first. */
    List<OutreachView> list(UUID organizationId, UUID orgLeadId);

    /**
     * The org's outbound inbox: one thread per contacted lead (with its messages),
     * most-recently-active first. Powers the dynamic Inbox screen.
     */
    List<InboxThreadView> listInbox(UUID organizationId);

    /** Save manual edits to a draft. */
    OutreachView update(UUID organizationId, UUID messageId, String subject, String body);

    /** Send a draft as the user's connected Gmail and mark it SENT. */
    OutreachView send(UUID organizationId, UUID orgLeadId, UUID messageId, UUID actorUserId);

    /** Send/reply rollup for the org (for analytics). */
    OutreachStats outreachStats(UUID organizationId);

    /** Per-team-member outreach activity within an org (for the team performance dashboard). */
    List<MemberOutreachStat> memberOutreachStats(UUID organizationId);

    /** One team member's outreach counts: messages dispatched and how many got a reply. */
    record MemberOutreachStat(UUID userId, long sent, long replied) {
    }
}
