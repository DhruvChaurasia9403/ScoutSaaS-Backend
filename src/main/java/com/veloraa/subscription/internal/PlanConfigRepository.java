package com.veloraa.subscription.internal;

import org.springframework.data.jpa.repository.JpaRepository;

interface PlanConfigRepository extends JpaRepository<PlanConfig, String> {
}
