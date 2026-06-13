package com.veloraa.intelligence.api;

import java.time.Instant;
import java.util.List;

/** The AI analysis of a lead, as returned to clients. */
public record AnalysisView(
        int healthScore,
        int websiteScore,
        int seoScore,
        int mobileScore,
        int socialScore,
        int opportunityScore,
        String summary,
        List<Gap> gaps,
        List<Recommendation> recommendations,
        String model,
        Instant createdAt) {

    public record Gap(String severity, String text) {
    }

    public record Recommendation(String solution, String rationale, String complexity) {
    }
}
