package com.veloraa.intelligence.internal;

import java.util.List;

/** The structured output we ask Gemini to return (parsed from its JSON response). */
record AnalysisJson(
        int healthScore,
        int websiteScore,
        int seoScore,
        int mobileScore,
        int socialScore,
        int opportunityScore,
        String summary,
        List<GapJson> gaps,
        List<RecommendationJson> recommendations) {

    record GapJson(String severity, String text) {
    }

    record RecommendationJson(String solution, String rationale, String complexity) {
    }
}
