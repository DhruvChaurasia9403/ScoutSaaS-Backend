package com.veloraa.bulk.internal;

import com.veloraa.bulk.api.BulkJobStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

interface BulkSendJobRepository extends JpaRepository<BulkSendJob, UUID> {

    List<BulkSendJob> findByStatusIn(Collection<BulkJobStatus> statuses);

    Optional<BulkSendJob> findFirstByOrganizationIdOrderByCreatedAtDesc(UUID organizationId);

    boolean existsByOrganizationIdAndStatusIn(UUID organizationId, Collection<BulkJobStatus> statuses);
}
