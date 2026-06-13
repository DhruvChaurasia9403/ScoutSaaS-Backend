package com.veloraa.crm.internal;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

interface CrmActivityRepository extends JpaRepository<CrmActivity, UUID> {

    List<CrmActivity> findByOrganizationIdAndOrgLeadIdOrderByCreatedAtDesc(UUID organizationId, UUID orgLeadId);
}
