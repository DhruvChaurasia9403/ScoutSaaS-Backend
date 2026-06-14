package com.veloraa.discovery.api;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The catalog of business niches a user can target. Each niche maps to one or more
 * OpenStreetMap tag selectors ({@code amenity=restaurant}, {@code shop=bakery}, ...).
 * Selecting niches both narrows the upstream Overpass query (so we only fetch what
 * the user asked for) and bounds which results are kept.
 *
 * <p>Keys are the enum names (e.g. {@code RESTAURANT}); they are the stable contract
 * the SPA sends in {@link DiscoveryRequest#niches()}.
 */
public enum Niche {

    RESTAURANT("Restaurant", "restaurant", sel("amenity", "restaurant"), sel("amenity", "fast_food")),
    CAFE("Cafe", "local_cafe", sel("amenity", "cafe")),
    BAR_PUB("Bar & Pub", "sports_bar", sel("amenity", "bar"), sel("amenity", "pub")),
    BAKERY("Bakery", "bakery_dining", sel("shop", "bakery")),
    HOTEL("Hotel & Stay", "hotel", sel("tourism", "hotel"), sel("tourism", "guest_house")),
    SALON_SPA("Salon & Spa", "content_cut", sel("shop", "hairdresser"), sel("shop", "beauty"), sel("leisure", "spa")),
    GYM_FITNESS("Gym & Fitness", "fitness_center", sel("leisure", "fitness_centre"), sel("amenity", "gym")),
    DENTIST("Dentist", "dentistry", sel("amenity", "dentist")),
    CLINIC("Clinic & Doctor", "medical_services", sel("amenity", "clinic"), sel("amenity", "doctors")),
    PHARMACY("Pharmacy", "local_pharmacy", sel("amenity", "pharmacy")),
    SCHOOL("School", "school", sel("amenity", "school"), sel("amenity", "college")),
    REAL_ESTATE("Real Estate", "real_estate_agent", sel("office", "estate_agent")),
    LAW_FIRM("Law Firm", "gavel", sel("office", "lawyer")),
    ACCOUNTANT("Accountant", "calculate", sel("office", "accountant")),
    AUTO_REPAIR("Auto Repair", "car_repair", sel("shop", "car_repair")),
    RETAIL("Retail Shop", "storefront", sel("shop", "clothes"), sel("shop", "convenience"),
            sel("shop", "supermarket"), sel("shop", "florist"), sel("shop", "jewelry"));

    /** OSM tags we read a business "category" from, in priority order. Must cover every selector tag above. */
    public static final List<String> CATEGORY_TAGS = List.of("shop", "amenity", "tourism", "leisure", "office", "craft");

    private final String label;
    private final String icon;
    private final List<Selector> selectors;

    Niche(String label, String icon, Selector... selectors) {
        this.label = label;
        this.icon = icon;
        this.selectors = List.of(selectors);
    }

    public String key() {
        return name();
    }

    public String label() {
        return label;
    }

    public String icon() {
        return icon;
    }

    /** A single {@code tag=value} OSM selector. */
    public record Selector(String tag, String value) {
    }

    private static Selector sel(String tag, String value) {
        return new Selector(tag, value);
    }

    /** Resolve a key to a niche, case-insensitively; {@code null} for unknown keys. */
    public static Niche fromKey(String key) {
        if (key == null || key.isBlank()) {
            return null;
        }
        for (Niche niche : values()) {
            if (niche.name().equalsIgnoreCase(key.trim())) {
                return niche;
            }
        }
        return null;
    }

    /**
     * Group the selected niches' selectors by OSM tag into a regex-friendly value set,
     * e.g. {@code {amenity=[restaurant, cafe], shop=[bakery]}}. Used to build one
     * compact Overpass query (a regex alternation per tag).
     */
    public static Map<String, Set<String>> selectorsByTag(Set<Niche> niches) {
        Map<String, Set<String>> byTag = new LinkedHashMap<>();
        for (Niche niche : niches) {
            for (Selector selector : niche.selectors) {
                byTag.computeIfAbsent(selector.tag(), t -> new LinkedHashSet<>()).add(selector.value());
            }
        }
        return byTag;
    }

    /** The flat set of acceptable OSM values across the selected niches (for post-filtering results). */
    public static Set<String> acceptedValues(Set<Niche> niches) {
        Set<String> values = new LinkedHashSet<>();
        for (Niche niche : niches) {
            for (Selector selector : niche.selectors) {
                values.add(selector.value());
            }
        }
        return values;
    }

    public static List<Niche> catalog() {
        return Arrays.asList(values());
    }
}
