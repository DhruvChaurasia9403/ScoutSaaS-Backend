package com.veloraa.auth.api;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;

/** Minimal user lookups for other modules (e.g. admin showing owner/member emails). */
public interface UserDirectoryFacade {

    /** Emails for the given user ids (missing ids are simply absent from the map). */
    Map<UUID, String> emailsByIds(Collection<UUID> userIds);

    /** Total registered users (for platform stats). */
    long userCount();
}
