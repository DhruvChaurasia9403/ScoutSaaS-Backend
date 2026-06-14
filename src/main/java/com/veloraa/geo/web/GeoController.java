package com.veloraa.geo.web;

import com.veloraa.geo.api.PlaceSuggestion;
import com.veloraa.geo.internal.PlaceAutocompleteService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** City autocomplete for the discovery search box. Authenticated; debounced + cached upstream. */
@RestController
@RequestMapping("/api/v1/geo")
class GeoController {

    private final PlaceAutocompleteService autocomplete;

    GeoController(PlaceAutocompleteService autocomplete) {
        this.autocomplete = autocomplete;
    }

    @GetMapping("/autocomplete")
    List<PlaceSuggestion> autocomplete(@RequestParam(name = "q", required = false) String query) {
        return autocomplete.suggest(query);
    }
}
