package com.veloraa.geo.internal;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.veloraa.geo.api.PlaceSuggestion;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * City autocomplete backed by the OpenStreetMap Nominatim API (same data family as
 * the Overpass discovery source, so suggested names line up with searchable areas).
 *
 * <p>Nominatim asks consumers to be gentle (≈1 req/s, identify via User-Agent), so we
 * (a) require a minimum query length, (b) cache results per normalized query in a
 * bounded LRU, and (c) degrade to an empty list on any upstream failure - autocomplete
 * must never surface an error to the user. The SPA additionally debounces input.
 */
@Service
public class PlaceAutocompleteService {

    private static final Logger log = LoggerFactory.getLogger(PlaceAutocompleteService.class);
    private static final String NOMINATIM_URL = "https://nominatim.openstreetmap.org/search";
    private static final String USER_AGENT = "Veloraa-LeadEngine/1.0 (https://veloraa.dev)";
    private static final int MIN_QUERY_LENGTH = 2;
    private static final int MAX_RESULTS = 6;
    private static final int CACHE_CAPACITY = 1000;

    /** OSM place types that represent a searchable settlement. */
    private static final Set<String> PLACE_TYPES = Set.of(
            "city", "town", "village", "municipality", "administrative", "borough", "suburb");

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final RestClient http;

    /** Bounded LRU cache: normalized query -> suggestions. Place data is static enough to cache without TTL. */
    private final Map<String, List<PlaceSuggestion>> cache = Collections.synchronizedMap(
            new LinkedHashMap<>(128, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, List<PlaceSuggestion>> eldest) {
                    return size() > CACHE_CAPACITY;
                }
            });

    PlaceAutocompleteService() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(4_000);
        factory.setReadTimeout(6_000);
        this.http = RestClient.builder()
                .requestFactory(factory)
                .defaultHeader("User-Agent", USER_AGENT)
                .build();
    }

    public List<PlaceSuggestion> suggest(String query) {
        if (query == null) {
            return List.of();
        }
        String normalized = query.trim().toLowerCase(Locale.ROOT);
        if (normalized.length() < MIN_QUERY_LENGTH) {
            return List.of();
        }
        List<PlaceSuggestion> cached = cache.get(normalized);
        if (cached != null) {
            return cached;
        }
        List<PlaceSuggestion> suggestions = fetch(query.trim());
        cache.put(normalized, suggestions);
        return suggestions;
    }

    private List<PlaceSuggestion> fetch(String query) {
        try {
            URI uri = UriComponentsBuilder.fromUriString(NOMINATIM_URL)
                    .queryParam("format", "jsonv2")
                    .queryParam("addressdetails", 1)
                    .queryParam("accept-language", "en")
                    .queryParam("limit", 12)
                    .queryParam("q", query)
                    .build()
                    .encode()
                    .toUri();
            String body = http.get().uri(uri).retrieve().body(String.class);
            return parse(body);
        } catch (Exception e) {
            log.warn("Nominatim autocomplete failed for '{}': {}", query, e.getMessage());
            return List.of(); // graceful: no suggestions rather than an error
        }
    }

    private List<PlaceSuggestion> parse(String json) throws Exception {
        List<PlaceSuggestion> results = new ArrayList<>();
        if (json == null || json.isBlank()) {
            return results;
        }
        JsonNode array = objectMapper.readTree(json);
        if (!array.isArray()) {
            return results;
        }
        Set<String> seen = new java.util.HashSet<>();
        for (JsonNode node : array) {
            String type = text(node, "type");
            String category = text(node, "category");
            if (!PLACE_TYPES.contains(type) && !"place".equals(category) && !"boundary".equals(category)) {
                continue;
            }
            JsonNode address = node.get("address");
            String city = cityName(node, address);
            if (city.isBlank()) {
                continue;
            }
            String state = address != null ? text(address, "state") : "";
            String country = address != null ? text(address, "country") : "";
            String dedupeKey = (city + "|" + state + "|" + country).toLowerCase(Locale.ROOT);
            if (!seen.add(dedupeKey)) {
                continue;
            }
            results.add(new PlaceSuggestion(city, blankToNull(state), blankToNull(country),
                    label(city, state, country), asDouble(node, "lat"), asDouble(node, "lon")));
            if (results.size() >= MAX_RESULTS) {
                break;
            }
        }
        return results;
    }

    private static String cityName(JsonNode node, JsonNode address) {
        if (address != null) {
            for (String key : new String[]{"city", "town", "village", "municipality", "county"}) {
                String value = text(address, key);
                if (!value.isBlank()) {
                    return value;
                }
            }
        }
        return text(node, "name");
    }

    private static String label(String city, String state, String country) {
        StringBuilder label = new StringBuilder(city);
        if (state != null && !state.isBlank()) {
            label.append(", ").append(state);
        }
        if (country != null && !country.isBlank()) {
            label.append(", ").append(country);
        }
        return label.toString();
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value == null || value.isNull() ? "" : value.asText("");
    }

    private static Double asDouble(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            return null;
        }
        try {
            return Double.parseDouble(value.asText());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }
}
