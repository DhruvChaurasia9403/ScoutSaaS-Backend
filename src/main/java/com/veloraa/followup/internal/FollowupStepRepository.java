package com.veloraa.followup.internal;

import com.veloraa.followup.api.StepStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

interface FollowupStepRepository extends JpaRepository<FollowupStep, UUID> {

    List<FollowupStep> findBySequenceIdOrderByStepOrder(UUID sequenceId);

    List<FollowupStep> findByStatusAndRunAtLessThanEqual(StepStatus status, Instant runAt);

    long countBySequenceIdAndStatus(UUID sequenceId, StepStatus status);
}
