package com.veloraa.followup.api;

import java.util.List;
import java.util.UUID;

/** A follow-up sequence and its steps for a lead. */
public record SequenceView(UUID id, FollowupStatus status, List<StepView> steps) {
}
