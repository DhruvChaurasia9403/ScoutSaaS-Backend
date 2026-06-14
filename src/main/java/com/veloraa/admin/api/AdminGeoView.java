package com.veloraa.admin.api;

import com.veloraa.shared.geo.GeoBucket;

import java.util.List;

/**
 * Platform-wide geographic activity for the admin globe: discovered-business
 * locations (always available) and approximate user locations (populated only when
 * IP geolocation is enabled).
 */
public record AdminGeoView(List<GeoBucket> businesses, List<GeoBucket> users) {
}
