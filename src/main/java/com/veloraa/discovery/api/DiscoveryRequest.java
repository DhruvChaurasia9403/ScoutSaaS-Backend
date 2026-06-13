package com.veloraa.discovery.api;

import jakarta.validation.constraints.NotBlank;

/** Where to look for leads. City is required; country/state/category narrow the search. */
public record DiscoveryRequest(
        String country,
        String state,
        @NotBlank(message = "city is required") String city,
        String category) {
}
