package com.veloraa.credit.internal;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

interface CreditWalletRepository extends JpaRepository<CreditWallet, UUID> {

    Optional<CreditWallet> findByOrganizationId(UUID organizationId);

    /**
     * Loads the wallet with a row-level write lock (SELECT ... FOR UPDATE). All
     * balance mutations go through this, so spending serializes per wallet and
     * double-spend is impossible by construction.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select w from CreditWallet w where w.organizationId = :orgId")
    Optional<CreditWallet> lockByOrganizationId(@Param("orgId") UUID organizationId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select w from CreditWallet w where w.id = :id")
    Optional<CreditWallet> lockById(@Param("id") UUID id);
}
