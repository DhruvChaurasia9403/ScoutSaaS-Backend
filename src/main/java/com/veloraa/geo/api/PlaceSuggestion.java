package com.veloraa.geo.api;

/**
 * A place autocomplete suggestion. {@code city} is the canonical place name we feed
 * back into discovery (it must match the OSM area name Overpass searches by);
 * {@code label} is the human-friendly "City, State, Country" string for the dropdown.
 */
public record PlaceSuggestion(
        String city,
        String state,
        String country,
        String label,
        Double lat,
        Double lon) {
}
