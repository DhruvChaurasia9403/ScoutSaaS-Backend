package com.veloraa.shared.geo;

/**
 * An aggregated geographic point for map/globe visualizations: a rounded
 * coordinate, a representative label (e.g. a city), and how many items fall there.
 */
public record GeoBucket(double lat, double lng, String label, long count) {
}
