package com.veloraa.auth.api;

import com.veloraa.shared.geo.GeoBucket;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Minimal user lookups for other modules (e.g. admin showing owner/member emails). */
public interface UserDirectoryFacade {

    /** Emails for the given user ids (missing ids are simply absent from the map). */
    Map<UUID, String> emailsByIds(Collection<UUID> userIds);

    /** Email + display name for a single user (for addressing platform emails). */
    Optional<UserContact> findContact(UUID userId);

    /** The user id registered to an email, if any (case-insensitive). For invite/membership checks. */
    Optional<UUID> findIdByEmail(String email);

    /** Total registered users (for platform stats). */
    long userCount();

    /** Ids of all platform-admin users (for operator/admin notification fan-out). */
    List<UUID> adminUserIds();

    /** Every registered user's contact (email + name) — for platform-wide operator broadcasts (admin use). */
    List<UserContact> allContacts();

    /** Approximate user locations, bucketed for the admin globe (admin use; empty unless geoip enabled). */
    List<GeoBucket> userGeoDistribution(int limit);

    /** A user's email and display name. */
    record UserContact(UUID userId, String email, String name) {
    }
}
