package com.veloraa.discovery.web;

import com.veloraa.discovery.api.DiscoveryConfigView;
import com.veloraa.discovery.api.DiscoveryFacade;
import com.veloraa.discovery.api.Niche;
import com.veloraa.discovery.api.NicheView;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Static discovery reference data the SPA needs to render the search controls
 * (the niche multi-select + run economics). Authenticated but org-independent.
 */
@RestController
@RequestMapping("/api/v1/discovery")
class DiscoveryCatalogController {

    private final DiscoveryFacade discovery;

    DiscoveryCatalogController(DiscoveryFacade discovery) {
        this.discovery = discovery;
    }

    @GetMapping("/niches")
    List<NicheView> niches() {
        return Niche.catalog().stream().map(NicheView::of).toList();
    }

    @GetMapping("/config")
    DiscoveryConfigView config() {
        return discovery.config();
    }
}
