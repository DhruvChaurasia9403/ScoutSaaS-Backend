package com.veloraa.intelligence.internal;

import com.veloraa.discovery.api.LeadView;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;

/** Turns a fetched page into the deterministic {@link SiteSignals}. */
@Component
class SignalExtractor {

    SiteSignals extract(LeadView lead, SiteFetcher.FetchResult fetch) {
        if (!lead.hasWebsite()) {
            return SiteSignals.noWebsite();
        }
        boolean https = lead.website().toLowerCase().startsWith("https");

        if (fetch == null || !fetch.reachable() || fetch.body() == null) {
            return new SiteSignals(true, https, false, false, false, false, false, 0, false,
                    fetch == null ? null : fetch.finalUrl(),
                    fetch == null ? null : fetch.status());
        }

        String html = fetch.body();
        String lower = html.toLowerCase();
        boolean hasTitle = lower.contains("<title") && lower.contains("</title>");
        boolean hasMetaDescription = lower.contains("name=\"description\"")
                || lower.contains("name='description'")
                || lower.contains("property=\"og:description\"");
        boolean hasViewport = lower.contains("name=\"viewport\"") || lower.contains("name='viewport'");
        boolean hasSchemaOrg = lower.contains("schema.org") || lower.contains("application/ld+json");
        int pageWeightKb = html.getBytes(StandardCharsets.UTF_8).length / 1024;
        boolean hasSocialLinks = lower.contains("facebook.com")
                || lower.contains("instagram.com")
                || lower.contains("linkedin.com");

        return new SiteSignals(true, https || fetch.https(), true, hasTitle, hasMetaDescription,
                hasViewport, hasSchemaOrg, pageWeightKb, hasSocialLinks, fetch.finalUrl(), fetch.status());
    }
}
