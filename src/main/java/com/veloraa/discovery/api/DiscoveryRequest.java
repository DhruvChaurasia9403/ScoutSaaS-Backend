package com.veloraa.discovery.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;

import java.util.List;

/**
 * Where and what to look for. {@code city} is required; {@code country}/{@code state}
 * narrow the geographic match. {@code niches} is the list of target business types
 * (see {@link Niche}) and must contain at least one - the user picks their niches
 * before a run so we never blast the whole city.
 */
public record DiscoveryRequest(
        String country,
        String state,
        @NotBlank(message = "city is required") String city,
        @NotEmpty(message = "select at least one niche") List<@NotBlank String> niches) {
}
