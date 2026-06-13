package com.veloraa.inbox.internal;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

interface EmailSuppressionRepository extends JpaRepository<EmailSuppression, UUID> {

    boolean existsByOrganizationIdAndEmail(UUID organizationId, String email);

    List<EmailSuppression> findByOrganizationIdOrderByCreatedAtDesc(UUID organizationId);
}
