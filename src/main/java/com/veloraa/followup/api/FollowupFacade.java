package com.veloraa.followup.api;

import java.util.Optional;
import java.util.UUID;

/** Start, inspect, and cancel a lead's follow-up sequence (Day 3/7/14 nudges). */
public interface FollowupFacade {

    /** Start (or return the existing active) follow-up sequence for a lead. */
    SequenceView startSequence(UUID organizationId, UUID orgLeadId, UUID actorUserId);

    /** Cancel the active sequence for a lead (e.g. they replied or moved stage). No-op if none. */
    void cancelForLead(UUID organizationId, UUID orgLeadId, String reason);

    Optional<SequenceView> getSequence(UUID organizationId, UUID orgLeadId);
}
