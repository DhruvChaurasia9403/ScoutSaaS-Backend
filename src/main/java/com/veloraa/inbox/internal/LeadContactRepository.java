package com.veloraa.inbox.internal;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

interface LeadContactRepository extends JpaRepository<LeadContact, UUID> {

    List<LeadContact> findByLeadId(UUID leadId);

    Optional<LeadContact> findByLeadIdAndOrganizationId(UUID leadId, UUID organizationId);
}
