package com.veloraa.subscription.api;

import java.util.EnumSet;
import java.util.Set;

/**
 * Subscription tiers. Each encodes the monthly credit allowance (drawn from the shared
 * credit pool), abuse caps, seat count, and the feature gates it unlocks. Prices are in
 * USD cents. Allowances are calibrated so the worst case (whole allowance spent on AI)
 * stays well above 90% gross margin on OpenRouter/Groq. See SUBSCRIPTION_DESIGN.md.
 */
public enum Plan {
    //          name          price  credits cap   seats roster  features
    FREE       ("Free",        0,     50,    50,   1,    100,    EnumSet.noneOf(Feature.class)),
    FREELANCER ("Freelancer",  1500,  500,   250,  1,    1000,   EnumSet.of(Feature.GMAIL_SEND)),
    PRO        ("Pro",         3900,  2000,  700,  2,    5000,   EnumSet.of(Feature.GMAIL_SEND, Feature.FOLLOWUPS, Feature.BULK)),
    AGENCY     ("Agency",      9900,  8000,  2000, 5,    20000,  EnumSet.of(Feature.GMAIL_SEND, Feature.FOLLOWUPS, Feature.BULK, Feature.TEAM_ANALYTICS)),
    SCALE      ("Scale",       24900, 25000, 6000, 25,   100000, EnumSet.allOf(Feature.class));

    private final String displayName;
    private final int monthlyPriceUsdCents;
    private final int monthlyCredits;
    private final int dailyAiCap;
    private final int seats;
    private final int maxRoster;
    private final Set<Feature> features;

    Plan(String displayName, int monthlyPriceUsdCents, int monthlyCredits, int dailyAiCap, int seats, int maxRoster, Set<Feature> features) {
        this.displayName = displayName;
        this.monthlyPriceUsdCents = monthlyPriceUsdCents;
        this.monthlyCredits = monthlyCredits;
        this.dailyAiCap = dailyAiCap;
        this.seats = seats;
        this.maxRoster = maxRoster;
        this.features = features;
    }

    public String displayName() { return displayName; }
    public int monthlyPriceUsdCents() { return monthlyPriceUsdCents; }
    public int monthlyCredits() { return monthlyCredits; }
    public int dailyAiCap() { return dailyAiCap; }
    public int seats() { return seats; }
    /** Max leads an org may hold in its roster (org_leads); discovery stops adding beyond this. */
    public int maxRoster() { return maxRoster; }
    public Set<Feature> features() { return features; }
    public boolean has(Feature feature) { return features.contains(feature); }

    /** Parse a stored code; unknown/blank falls back to FREE (never throws). */
    public static Plan fromCode(String code) {
        if (code == null) {
            return FREE;
        }
        try {
            return Plan.valueOf(code.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            return FREE;
        }
    }
}
