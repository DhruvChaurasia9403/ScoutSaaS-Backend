package com.veloraa.discovery.internal;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

interface LeadRepository extends JpaRepository<Lead, UUID> {

    Optional<Lead> findByDedupeHash(String dedupeHash);

    List<Lead> findByIdIn(Collection<UUID> ids);

    /** Discovered-business locations bucketed to ~0.1° (~11 km) for the admin globe. Returns [lat, lng, city, count]. */
    @Query(value = "SELECT round(cast(lat as numeric), 1) AS lat, round(cast(lng as numeric), 1) AS lng, "
            + "max(city) AS label, count(*) AS cnt FROM leads "
            + "WHERE lat IS NOT NULL AND lng IS NOT NULL "
            + "GROUP BY round(cast(lat as numeric), 1), round(cast(lng as numeric), 1) "
            + "ORDER BY cnt DESC LIMIT :limit", nativeQuery = true)
    List<Object[]> aggregateLeadGeo(@Param("limit") int limit);
}
