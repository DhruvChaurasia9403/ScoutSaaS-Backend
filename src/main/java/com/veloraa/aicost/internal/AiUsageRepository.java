package com.veloraa.aicost.internal;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.UUID;

interface AiUsageRepository extends JpaRepository<AiUsage, UUID> {

    long countByOrganizationIdAndCreatedAtGreaterThanEqual(UUID organizationId, Instant from);
}
