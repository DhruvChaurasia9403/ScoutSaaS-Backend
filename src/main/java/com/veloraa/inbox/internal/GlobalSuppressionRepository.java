package com.veloraa.inbox.internal;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

interface GlobalSuppressionRepository extends JpaRepository<GlobalSuppression, UUID> {

    boolean existsByEmailHash(String emailHash);
}
