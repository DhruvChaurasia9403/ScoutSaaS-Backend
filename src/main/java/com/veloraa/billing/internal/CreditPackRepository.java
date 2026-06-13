package com.veloraa.billing.internal;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

interface CreditPackRepository extends JpaRepository<CreditPack, UUID> {

    List<CreditPack> findByActiveTrueOrderBySortOrderAsc();

    Optional<CreditPack> findByCodeAndActiveTrue(String code);
}
