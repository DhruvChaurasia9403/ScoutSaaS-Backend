package com.veloraa.discovery.internal;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.veloraa.discovery.api.DiscoveryRequest;
import com.veloraa.discovery.api.Niche;
import com.veloraa.shared.error.AppException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Pulls businesses from the Google Places API (New) "Text Search". This is the paid,
 * higher-quality lead source: it returns curated business listings with a verified
 * name, formatted address, phone and website far more often than OSM does, which means
 * a much higher share of results are actually contactable.
 *
 * <p>Cost is controlled two ways: a tight {@code X-Goog-FieldMask} (we only ask for the
 * fields we ingest, so we stay on the cheapest SKU that still returns contact data), and
 * one request per selected niche capped at {@code pageSize=20} (no pagination) — so a run
 * costs at most one billable Text Search per niche.
 *
 * <p>This bean is only <em>used</em> when {@code veloraa.discovery.google.api-key} is set;
 * {@link LeadSourceRouter} decides. It is always instantiated (cheap) so the router can
 * hold a reference either way.
 */
@Component
class GooglePlacesAdapter implements LeadSourceAdapter {

    private static final Logger log = LoggerFactory.getLogger(GooglePlacesAdapter.class);
    private static final String TEXT_SEARCH_URL = "https://places.googleapis.com/v1/places:searchText";
    // Only the fields we map into a lead. Keeping the mask tight keeps us on the cheaper
    // SKU tier and avoids paying for atmosphere data (reviews, opening hours, photos…).
    private static final String FIELD_MASK = String.join(",",
            "places.displayName",
            "places.formattedAddress",
            "places.location",
            "places.nationalPhoneNumber",
            "places.internationalPhoneNumber",
            "places.websiteUri",
            "places.primaryTypeDisplayName");
    private static final int PAGE_SIZE = 20;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final RestClient http;
    private final DiscoveryProperties properties;

    GooglePlacesAdapter(DiscoveryProperties properties) {
        this.properties = properties;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(10_000);
        factory.setReadTimeout(30_000);
        this.http = RestClient.builder().requestFactory(factory).build();
    }

    @Override
    public String sourceName() {
        return "GOOGLE";
    }

    @Override
    public List<DiscoveredBusiness> search(DiscoveryRequest request) {
        String apiKey = properties.getGoogle().getApiKey();
        if (apiKey == null || apiKey.isBlank()) {
            // Defensive: the router only calls us when a key is present.
            throw AppException.upstream("Google Places is not configured.");
        }
        Set<Niche> niches = resolveNiches(request.niches());
        String locality = buildLocality(request);

        // One Text Search per niche, de-duplicated across niches by name+address so a
        // business tagged under two niches isn't ingested twice.
        Map<String, DiscoveredBusiness> byKey = new LinkedHashMap<>();
        for (Niche niche : niches) {
            String textQuery = niche.label() + " in " + locality;
            for (DiscoveredBusiness business : searchOne(textQuery, niche, request, apiKey)) {
                byKey.putIfAbsent(dedupeKey(business), business);
            }
        }
        return new ArrayList<>(byKey.values());
    }

    private List<DiscoveredBusiness> searchOne(String textQuery, Niche niche,
                                               DiscoveryRequest request, String apiKey) {
        String body;
        try {
            body = objectMapper.writeValueAsString(Map.of(
                    "textQuery", textQuery,
                    "pageSize", PAGE_SIZE,
                    "languageCode", "en"));
        } catch (Exception e) {
            // Building a tiny constant-shape JSON object should never fail.
            throw AppException.upstream("Could not build the Google Places request.");
        }

        String response;
        try {
            response = http.post()
                    .uri(TEXT_SEARCH_URL)
                    .contentType(MediaType.APPLICATION_JSON)
                    .header("X-Goog-Api-Key", apiKey)
                    .header("X-Goog-FieldMask", FIELD_MASK)
                    .body(body)
                    .retrieve()
                    .body(String.class);
        } catch (RestClientException e) {
            log.warn("Google Places request failed for query '{}': {}", textQuery, e.getMessage());
            throw AppException.upstream("Lead source (Google Places) is unavailable right now. Please try again.");
        }
        return parse(response, niche, request);
    }

    private List<DiscoveredBusiness> parse(String json, Niche niche, DiscoveryRequest request) {
        List<DiscoveredBusiness> results = new ArrayList<>();
        if (json == null || json.isBlank()) {
            return results;
        }
        try {
            JsonNode places = objectMapper.readTree(json).get("places");
            if (places == null || !places.isArray()) {
                return results;
            }
            for (JsonNode place : places) {
                String name = text(place.path("displayName"), "text");
                if (name.isBlank()) {
                    continue;
                }
                String address = place.path("formattedAddress").asText("");
                String phone = firstNonBlank(
                        place.path("nationalPhoneNumber").asText(""),
                        place.path("internationalPhoneNumber").asText(""));
                String website = place.path("websiteUri").asText("");

                Double lat = coordinate(place, "latitude");
                Double lng = coordinate(place, "longitude");

                // Category = the niche the user searched for (Google's primaryTypeDisplayName
                // is a fine fallback), so leads display a clean, human category.
                String primaryType = text(place.path("primaryTypeDisplayName"), "text");
                String category = niche.label();
                if (category.isBlank()) {
                    category = primaryType;
                }

                results.add(new DiscoveredBusiness(
                        name,
                        category.isBlank() ? null : category,
                        request.country(),
                        request.state(),
                        request.city(),
                        address.isBlank() ? null : address,
                        lat,
                        lng,
                        phone.isBlank() ? null : phone,
                        null, // Places does not expose email; it's enriched later from the website.
                        website.isBlank() ? null : website,
                        new LinkedHashMap<>()));
            }
        } catch (Exception e) {
            log.warn("Failed to parse Google Places response: {}", e.getMessage());
        }
        return results;
    }

    /** Build the "…, city, state, country" locality suffix, skipping blank parts. */
    private static String buildLocality(DiscoveryRequest request) {
        StringBuilder sb = new StringBuilder(request.city().trim());
        appendPart(sb, request.state());
        appendPart(sb, request.country());
        return sb.toString();
    }

    private static void appendPart(StringBuilder sb, String part) {
        if (part != null && !part.isBlank()) {
            sb.append(", ").append(part.trim());
        }
    }

    /** Resolve the request's niche keys to the catalog, dropping unknowns. At least one must be valid. */
    private static Set<Niche> resolveNiches(List<String> keys) {
        Set<Niche> niches = EnumSet.noneOf(Niche.class);
        if (keys != null) {
            for (String key : keys) {
                Niche niche = Niche.fromKey(key);
                if (niche != null) {
                    niches.add(niche);
                }
            }
        }
        if (niches.isEmpty()) {
            throw AppException.validation("Select at least one valid niche to search.");
        }
        return niches;
    }

    private static Double coordinate(JsonNode place, String field) {
        JsonNode location = place.get("location");
        if (location != null && location.has(field)) {
            return location.get(field).asDouble();
        }
        return null;
    }

    private static String dedupeKey(DiscoveredBusiness b) {
        String name = b.name() == null ? "" : b.name().toLowerCase(Locale.ROOT).trim();
        String addr = b.address() == null ? "" : b.address().toLowerCase(Locale.ROOT).trim();
        return name + "|" + addr;
    }

    private static String text(JsonNode node, String key) {
        return node != null && node.has(key) ? node.get(key).asText("") : "";
    }

    private static String firstNonBlank(String... values) {
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                return value;
            }
        }
        return "";
    }
}
