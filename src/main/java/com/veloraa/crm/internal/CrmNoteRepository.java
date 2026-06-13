package com.veloraa.crm.internal;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

interface CrmNoteRepository extends JpaRepository<CrmNote, UUID> {

    List<CrmNote> findByOrganizationIdAndOrgLeadIdOrderByCreatedAtDesc(UUID organizationId, UUID orgLeadId);
}
