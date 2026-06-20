package com.veloraa.auth.internal;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

interface UserRepository extends JpaRepository<User, UUID> {

    Optional<User> findByGoogleSub(String googleSub);

    Optional<User> findByEmail(String email);

    Optional<User> findByReferralCode(String referralCode);

    /** Ids of all platform-admin users (for operator notification fan-out). */
    @Query("select u.id from User u where u.platformRole = com.veloraa.auth.api.PlatformRole.ADMIN")
    List<UUID> findAdminIds();

    /** Store a user's approximate location (its own transaction; called off the request thread). */
    @Modifying
    @Transactional
    @Query("update User u set u.geoCity = :city, u.geoCountry = :country, "
            + "u.geoLat = :lat, u.geoLng = :lng, u.geoLocatedAt = :at where u.id = :id")
    int updateGeo(@Param("id") UUID id, @Param("city") String city, @Param("country") String country,
                  @Param("lat") double lat, @Param("lng") double lng, @Param("at") Instant at);

    /** Approximate user locations bucketed to ~0.1° (~11 km) for the admin globe. Returns [lat, lng, city, count]. */
    @Query(value = "SELECT round(cast(geo_lat as numeric), 1) AS lat, round(cast(geo_lng as numeric), 1) AS lng, "
            + "max(geo_city) AS label, count(*) AS cnt FROM users "
            + "WHERE geo_lat IS NOT NULL AND geo_lng IS NOT NULL "
            + "GROUP BY round(cast(geo_lat as numeric), 1), round(cast(geo_lng as numeric), 1) "
            + "ORDER BY cnt DESC LIMIT :limit", nativeQuery = true)
    List<Object[]> aggregateUserGeo(@Param("limit") int limit);
}
