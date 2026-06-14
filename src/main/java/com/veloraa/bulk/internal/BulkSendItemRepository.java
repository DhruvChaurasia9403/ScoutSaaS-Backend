package com.veloraa.bulk.internal;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

interface BulkSendItemRepository extends JpaRepository<BulkSendItem, UUID> {

    Optional<BulkSendItem> findFirstByJobIdAndStatus(UUID jobId, BulkItemStatus status);

    long countByJobIdAndStatusIn(UUID jobId, Collection<BulkItemStatus> statuses);

    List<BulkSendItem> findByJobIdAndStatus(UUID jobId, BulkItemStatus status);
}
