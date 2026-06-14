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

    /**
     * Whether this business is reachable through at least one channel. Businesses
     * with no email, phone, or website are dropped at ingestion - we never surface a
     * lead a user could not actually contact.
     */
    boolean hasContact() {
        return notBlank(email) || notBlank(phone) || notBlank(website);
    }

    private static boolean notBlank(String value) {
        return value != null && !value.isBlank();
    }
}
