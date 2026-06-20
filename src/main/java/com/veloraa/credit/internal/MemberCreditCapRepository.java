package com.veloraa.credit.internal;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

interface MemberCreditCapRepository extends JpaRepository<MemberCreditCap, UUID> {

    Optional<MemberCreditCap> findByOrganizationIdAndUserId(UUID organizationId, UUID userId);

    List<MemberCreditCap> findByOrganizationId(UUID organizationId);
}
