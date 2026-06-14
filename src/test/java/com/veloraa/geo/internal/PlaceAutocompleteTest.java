package com.veloraa.geo.internal;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Guard behaviour for the autocomplete service that needs no network: too-short and
 * blank queries short-circuit to an empty list (so we never hit Nominatim for them).
 */
class PlaceAutocompleteTest {

    private final PlaceAutocompleteService service = new PlaceAutocompleteService();

    @Test
    void shortOrBlankQueriesReturnEmptyWithoutCallingUpstream() {
        assertThat(service.suggest(null)).isEmpty();
        assertThat(service.suggest("")).isEmpty();
        assertThat(service.suggest("   ")).isEmpty();
        assertThat(service.suggest("m")).isEmpty(); // below the 2-char minimum
    }
}
