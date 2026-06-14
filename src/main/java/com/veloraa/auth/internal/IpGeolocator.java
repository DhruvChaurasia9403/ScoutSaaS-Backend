package com.veloraa.auth.internal;

import java.util.Optional;

/** Resolves an approximate, city-level location from a client IP. Best-effort. */
interface IpGeolocator {

    Optional<GeoLocation> locate(String ip);

    record GeoLocation(String city, String country, double lat, double lng) {
    }
}
