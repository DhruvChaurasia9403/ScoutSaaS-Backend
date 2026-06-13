package com.veloraa.inbox.api;

import java.util.List;
import java.util.UUID;

/** Do-not-email lists checked before every send: a per-org list plus a platform-wide one. */
public interface SuppressionFacade {

    /** True if the email is suppressed for this org OR globally across the whole platform. */
    boolean isSuppressed(UUID organizationId, String email);

    SuppressionView suppress(UUID organizationId, String email, String reason);

    List<SuppressionView> list(UUID organizationId);

    /** Suppress an email platform-wide (one opt-out stops every ScoutSaaS user). Idempotent. */
    void suppressGlobally(String email, String reason);

    /** True if the email is on the platform-wide do-not-contact list. */
    boolean isGloballySuppressed(String email);
}
