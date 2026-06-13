package com.veloraa.discovery.internal;

import java.util.Map;

/** A business returned by a {@link LeadSourceAdapter}, before it is merged into the pool. */
record DiscoveredBusiness(
        String name,
        String category,
        String country,
        String state,
        String city,
        String address,
        Double lat,
        Double lng,
        String phone,
        String email,
        String website,
        Map<String, String> socials) {

    boolean hasWebsite() {
        return website != null && !website.isBlank();
    }
}
