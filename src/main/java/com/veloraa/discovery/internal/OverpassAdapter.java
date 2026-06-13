package com.veloraa.discovery.internal;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.veloraa.discovery.api.DiscoveryRequest;
import com.veloraa.shared.error.AppException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Pulls businesses from the OpenStreetMap Overpass API for a city. Returns every
 * named business (with its website status) so the analysis step can decide which
 * are worth pursuing.
 */
@Component
class OverpassAdapter implements LeadSourceAdapter {

    private static final Logger log = LoggerFactory.getLogger(OverpassAdapter.class);
    private static final String OVERPASS_URL = "https://overpass-api.de/api/interpreter";

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final RestClient http;

    OverpassAdapter() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(10_000);
        factory.setReadTimeout(95_000); // Overpass can be slow; its own timeout is 90s
        this.http = RestClient.builder().requestFactory(factory).build();
    }

    @Override
    public String sourceName() {
        return "OSM";
    }

    @Override
    public List<DiscoveredBusiness> search(DiscoveryRequest request) {
        String query = buildQuery(request.city());
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("data", query);

        String body;
        try {
            body = http.post()
                    .uri(OVERPASS_URL)
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .retrieve()
                    .body(String.class);
        } catch (RestClientException e) {
            log.warn("Overpass request failed for city '{}': {}", request.city(), e.getMessage());
            throw AppException.upstream("Lead source (Overpass) is unavailable right now. Please try again.");
        }

        List<DiscoveredBusiness> businesses = parse(body, request);
        String category = request.category();
        if (category != null && !category.isBlank()) {
            String wanted = category.toLowerCase();
            businesses = businesses.stream()
                    .filter(b -> b.category() != null && b.category().toLowerCase().contains(wanted))
                    .toList();
        }
        return businesses;
    }

    private static String buildQuery(String city) {
        return "[out:json][timeout:90];"
                + "area[\"name\"=\"" + city.replace("\"", "") + "\"]->.searchArea;"
                + "("
                + "  node[\"shop\"](area.searchArea);"
                + "  way[\"shop\"](area.searchArea);"
                + "  node[\"amenity\"~\"restaurant|cafe|bar|pub|dentist|clinic|pharmacy\"](area.searchArea);"
                + "  way[\"amenity\"~\"restaurant|cafe|bar|pub|dentist|clinic|pharmacy\"](area.searchArea);"
                + "  node[\"craft\"](area.searchArea);"
                + "  way[\"craft\"](area.searchArea);"
                + ");"
                + "out center tags;";
    }

    private List<DiscoveredBusiness> parse(String json, DiscoveryRequest request) {
        List<DiscoveredBusiness> results = new ArrayList<>();
        if (json == null) {
            return results;
        }
        try {
            JsonNode elements = objectMapper.readTree(json).get("elements");
            if (elements == null || !elements.isArray()) {
                return results;
            }
            for (JsonNode element : elements) {
                JsonNode tags = element.get("tags");
                if (tags == null) {
                    continue;
                }
                String name = text(tags, "name");
                if (name.isBlank()) {
                    continue;
                }

                String category = firstNonBlank(text(tags, "shop"), text(tags, "amenity"), text(tags, "craft"));
                String street = text(tags, "addr:street");
                String houseNumber = text(tags, "addr:housenumber");
                String address = (street + " " + houseNumber).trim();

                String phone = firstNonBlank(text(tags, "phone"), text(tags, "contact:phone"));
                String email = firstNonBlank(text(tags, "email"), text(tags, "contact:email"));
                String website = firstNonBlank(text(tags, "website"), text(tags, "contact:website"), text(tags, "url"));

                Map<String, String> socials = new LinkedHashMap<>();
                putIfPresent(socials, "facebook", firstNonBlank(text(tags, "contact:facebook"), text(tags, "facebook")));
                putIfPresent(socials, "instagram", firstNonBlank(text(tags, "contact:instagram"), text(tags, "instagram")));

                Double lat = coordinate(element, "lat");
                Double lng = coordinate(element, "lon");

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
                        email.isBlank() ? null : email,
                        website.isBlank() ? null : website,
                        socials));
            }
        } catch (Exception e) {
            log.warn("Failed to parse Overpass response: {}", e.getMessage());
        }
        return results;
    }

    private static Double coordinate(JsonNode element, String field) {
        if (element.has(field)) {
            return element.get(field).asDouble();
        }
        JsonNode center = element.get("center");
        if (center != null && center.has(field)) {
            return center.get(field).asDouble();
        }
        return null;
    }

    private static String text(JsonNode tags, String key) {
        return tags.has(key) ? tags.get(key).asText("") : "";
    }

    private static String firstNonBlank(String... values) {
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                return value;
            }
        }
        return "";
    }

    private static void putIfPresent(Map<String, String> map, String key, String value) {
        if (value != null && !value.isBlank()) {
            map.put(key, value);
        }
    }
}
