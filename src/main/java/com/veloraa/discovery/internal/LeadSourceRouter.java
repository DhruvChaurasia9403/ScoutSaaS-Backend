package com.veloraa.discovery.internal;

import com.veloraa.discovery.api.DiscoveryRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * The single {@link LeadSourceAdapter} that {@link DiscoveryService} injects. It routes
 * every run to the configured source:
 *
 * <ul>
 *   <li>{@code GOOGLE_MAPS_API_KEY} set → Google Places (New), the paid primary source.</li>
 *   <li>otherwise → OpenStreetMap/Overpass, the free fallback.</li>
 * </ul>
 *
 * <p>Selection is deterministic per run (config decides, not runtime luck), so
 * {@code sourceName()} and {@code search()} always agree and a lead is tagged with the
 * source it truly came from — no shared mutable state, safe under concurrent runs. If
 * Google is enabled but a specific request errors, the exception propagates so the
 * caller refunds the search hold and the user simply retries (we do NOT silently fall
 * back to OSM mid-run, which would mis-tag results).
 */
@Component
@Primary
class LeadSourceRouter implements LeadSourceAdapter {

    private static final Logger log = LoggerFactory.getLogger(LeadSourceRouter.class);

    private final GooglePlacesAdapter google;
    private final OverpassAdapter osm;
    private final DiscoveryProperties properties;

    LeadSourceRouter(GooglePlacesAdapter google, OverpassAdapter osm, DiscoveryProperties properties) {
        this.google = google;
        this.osm = osm;
        this.properties = properties;
    }

    private LeadSourceAdapter active() {
        return properties.getGoogle().isEnabled() ? google : osm;
    }

    @Override
    public String sourceName() {
        return active().sourceName();
    }

    @Override
    public List<DiscoveredBusiness> search(DiscoveryRequest request) {
        LeadSourceAdapter source = active();
        if (log.isDebugEnabled()) {
            log.debug("Discovery run using source '{}' for city '{}'", source.sourceName(), request.city());
        }
        return source.search(request);
    }
}
