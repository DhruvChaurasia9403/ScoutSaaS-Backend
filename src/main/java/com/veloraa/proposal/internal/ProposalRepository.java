package com.veloraa.proposal.internal;

import com.veloraa.proposal.api.ProposalStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

interface ProposalRepository extends JpaRepository<Proposal, UUID> {

    List<Proposal> findByOrgLeadIdOrderByCreatedAtDesc(UUID orgLeadId);

    Optional<Proposal> findByIdAndOrganizationId(UUID id, UUID organizationId);

    Optional<Proposal> findByShareToken(String shareToken);

    long countByOrganizationId(UUID organizationId);

    long countByOrganizationIdAndStatus(UUID organizationId, ProposalStatus status);

    long countByOrganizationIdAndStatusIn(UUID organizationId, Collection<ProposalStatus> statuses);
}
