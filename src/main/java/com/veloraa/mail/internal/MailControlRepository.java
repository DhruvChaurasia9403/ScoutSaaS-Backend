package com.veloraa.mail.internal;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

/** At most one row — the platform email switch. */
interface MailControlRepository extends JpaRepository<MailControl, UUID> {
}
