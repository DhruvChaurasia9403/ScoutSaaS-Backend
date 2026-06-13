package com.veloraa.followup.api;

import java.time.Instant;

/** One scheduled follow-up step. */
public record StepView(int stepOrder, Instant runAt, StepStatus status, Instant sentAt) {
}
