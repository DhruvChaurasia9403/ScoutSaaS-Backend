package com.veloraa.discovery.internal;

import com.veloraa.discovery.api.DiscoveryRequest;

import java.util.List;

/**
 * A source of business listings. Overpass/OpenStreetMap is the first implementation;
 * Google Places or Foursquare can be added later without touching callers - the seam
 * that protects us from Overpass's lack of an SLA and patchy coverage.
 */
interface LeadSourceAdapter {

    /** Identifier stored on each lead (e.g. "OSM"). */
    String sourceName();

    List<DiscoveredBusiness> search(DiscoveryRequest request);
}
