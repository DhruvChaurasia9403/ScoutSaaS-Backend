package com.veloraa.discovery.internal;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

interface LeadRepository extends JpaRepository<Lead, UUID> {

    Optional<Lead> findByDedupeHash(String dedupeHash);

    List<Lead> findByIdIn(Collection<UUID> ids);
}
