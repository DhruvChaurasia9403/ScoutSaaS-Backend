package com.veloraa.auth.internal;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * Records a user's approximate (city-level) location from their request IP, off the
 * request thread. Throttled by {@code geoip.refresh-after} and entirely best-effort —
 * it never blocks or fails a login. No-op unless {@code veloraa.geoip.enabled=true}.
 */
@Service
public class UserGeoService {

    private static final Logger log = LoggerFactory.getLogger(UserGeoService.class);

    private final IpGeolocator geolocator;
    private final UserRepository users;
    private final GeoIpProperties properties;

    UserGeoService(IpGeolocator geolocator, UserRepository users, GeoIpProperties properties) {
        this.geolocator = geolocator;
        this.users = users;
        this.properties = properties;
    }

    @Async
    public void recordLoginLocation(UUID userId, String ip) {
        try {
            if (userId == null || !properties.isEnabled()) {
                return;
            }
            User user = users.findById(userId).orElse(null);
            if (user == null) {
                return;
            }
            Instant last = user.getGeoLocatedAt();
            if (last != null && last.isAfter(Instant.now().minus(properties.getRefreshAfter()))) {
                return; // still fresh — don't re-geolocate
            }
            Optional<IpGeolocator.GeoLocation> located = geolocator.locate(ip);
            located.ifPresent(geo ->
                    users.updateGeo(userId, geo.city(), geo.country(), geo.lat(), geo.lng(), Instant.now()));
        } catch (Exception e) {
            log.debug("Could not record login location for user {}: {}", userId, e.toString());
        }
    }
}
