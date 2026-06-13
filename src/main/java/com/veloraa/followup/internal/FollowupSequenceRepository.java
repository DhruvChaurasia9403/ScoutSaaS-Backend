package com.veloraa.followup.internal;

import com.veloraa.followup.api.FollowupStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

interface FollowupSequenceRepository extends JpaRepository<FollowupSequence, UUID> {

    Optional<FollowupSequence> findByOrganizationIdAndOrgLeadIdAndStatus(
            UUID organizationId, UUID orgLeadId, FollowupStatus status);

    Optional<FollowupSequence> findFirstByOrganizationIdAndOrgLeadIdOrderByCreatedAtDesc(
            UUID organizationId, UUID orgLeadId);
}
