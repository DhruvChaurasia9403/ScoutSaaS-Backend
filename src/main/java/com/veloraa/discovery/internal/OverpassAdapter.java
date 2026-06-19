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
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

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
        Set<Niche> niches = resolveNiches(request.niches());
        String query = buildQuery(request.city(), Niche.selectorsByTag(niches));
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

        // Safety net: the query is already niche-scoped, but a returned element can
        // carry several tags - keep only those whose category is in the chosen set.
        Set<String> accepted = Niche.acceptedValues(niches).stream()
                .map(v -> v.toLowerCase(Locale.ROOT)).collect(Collectors.toSet());
        return parse(body, request).stream()
                .filter(b -> b.category() != null && accepted.contains(b.category().toLowerCase(Locale.ROOT)))
                .toList();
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

    private static String buildQuery(String city, Map<String, Set<String>> selectorsByTag) {
        StringBuilder query = new StringBuilder("[out:json][timeout:90];")
                .append("area[\"name\"=\"").append(sanitizeCity(city)).append("\"]->.searchArea;(");
        for (Map.Entry<String, Set<String>> entry : selectorsByTag.entrySet()) {
            String tag = entry.getKey();
            String regex = "^(" + String.join("|", entry.getValue()) + ")$";
            query.append("node[\"").append(tag).append("\"~\"").append(regex).append("\"](area.searchArea);");
            query.append("way[\"").append(tag).append("\"~\"").append(regex).append("\"](area.searchArea);");
        }
        return query.append(");out center tags;").toString();
    }

    /**
     * The city is the only user-controlled value interpolated into the Overpass QL
     * string. Strip the characters that could break out of (or escape) the quoted
     * {@code "name"="..."} literal — double quotes, backslashes and control chars —
     * and bound the length. Overpass is read-only OSM, but this keeps the query
     * well-formed and injection-proof regardless of input.
     */
    private static String sanitizeCity(String city) {
        String cleaned = city.replaceAll("[\"\\\\\\p{Cntrl}]", "").trim();
        return cleaned.length() > 120 ? cleaned.substring(0, 120) : cleaned;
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

                String category = "";
                for (String categoryTag : Niche.CATEGORY_TAGS) {
                    category = firstNonBlank(category, text(tags, categoryTag));
                }
                String street = text(tags, "addr:street");
                String houseNumber = text(tags, "addr:housenumber");
                String address = (street + " " + houseNumber).trim();

                // Widen the contact net across OSM's tag variants — incl. mobile + WhatsApp numbers
                // (mobiles are far more likely to be WhatsApp-reachable for outreach).
                String phone = firstNonBlank(text(tags, "phone"), text(tags, "contact:phone"),
                        text(tags, "contact:mobile"), text(tags, "mobile"), text(tags, "contact:whatsapp"));
                String email = firstNonBlank(text(tags, "email"), text(tags, "contact:email"));
                String website = firstNonBlank(text(tags, "website"), text(tags, "contact:website"),
                        text(tags, "url"), text(tags, "contact:url"));

                Map<String, String> socials = new LinkedHashMap<>();
                putIfPresent(socials, "facebook", firstNonBlank(text(tags, "contact:facebook"), text(tags, "facebook")));
                putIfPresent(socials, "instagram", firstNonBlank(text(tags, "contact:instagram"), text(tags, "instagram")));
                putIfPresent(socials, "whatsapp", firstNonBlank(text(tags, "contact:whatsapp"), text(tags, "whatsapp")));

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
