package com.veloraa.discovery.api;

/** A selectable niche for the discovery UI: stable {@code key}, display {@code label}, and an icon hint. */
public record NicheView(String key, String label, String icon) {

    public static NicheView of(Niche niche) {
        return new NicheView(niche.key(), niche.label(), niche.icon());
    }
}
