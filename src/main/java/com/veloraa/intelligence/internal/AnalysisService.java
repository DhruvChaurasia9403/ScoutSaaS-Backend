package com.veloraa.intelligence.internal;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.veloraa.ai.api.GeminiClient;
import com.veloraa.aicost.api.AiUsageFacade;
import com.veloraa.credit.api.CreditFacade;
import com.veloraa.discovery.api.DiscoveryFacade;
import com.veloraa.discovery.api.LeadView;
import com.veloraa.intelligence.api.AnalysisView;
import com.veloraa.intelligence.api.IntelligenceFacade;
import com.veloraa.shared.error.AppException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Runs a credit-gated lead analysis: hold 1 credit, gather deterministic signals,
 * ask Gemini to score them, persist, and CAPTURE the credit. Any failure RELEASES
 * the hold so the user is never charged for analysis that didn't complete. The
 * external calls happen outside any DB transaction; each credit op and the save
 * run in their own.
 */
@Service
class AnalysisService implements IntelligenceFacade {

    private static final Logger log = LoggerFactory.getLogger(AnalysisService.class);
    private static final int ANALYSIS_COST = 1;

    private final DiscoveryFacade discovery;
    private final CreditFacade credit;
    private final SiteFetcher siteFetcher;
    private final SignalExtractor signalExtractor;
    private final GeminiClient gemini;
    private final AiUsageFacade aiUsage;
    private final ObjectMapper objectMapper;
    private final LeadAnalysisRepository analyses;

    AnalysisService(DiscoveryFacade discovery, CreditFacade credit, SiteFetcher siteFetcher,
                    SignalExtractor signalExtractor, GeminiClient gemini, AiUsageFacade aiUsage,
                    ObjectMapper objectMapper, LeadAnalysisRepository analyses) {
        this.discovery = discovery;
        this.credit = credit;
        this.siteFetcher = siteFetcher;
        this.signalExtractor = signalExtractor;
        this.gemini = gemini;
        this.aiUsage = aiUsage;
        this.objectMapper = objectMapper;
        this.analyses = analyses;
    }

    @Override
    public AnalysisView analyze(UUID organizationId, UUID orgLeadId, UUID actorUserId) {
        LeadView lead = discovery.getLead(organizationId, orgLeadId)
                .orElseThrow(() -> AppException.notFound("Lead not found: " + orgLeadId));
        aiUsage.enforceDailyLimit(organizationId);

        UUID holdId = credit.hold(organizationId, ANALYSIS_COST, "ANALYZE_LEAD", orgLeadId, null, actorUserId);
        try {
            SiteFetcher.FetchResult fetch = siteFetcher.fetch(lead.website());
            // Free contactability win: if OSM gave us no email, scrape one from the page we just fetched.
            if ((lead.email() == null || lead.email().isBlank()) && fetch.reachable() && fetch.body() != null) {
                extractEmail(fetch.body()).ifPresent(found -> {
                    try {
                        discovery.enrichEmail(lead.leadId(), found);
                    } catch (RuntimeException ignore) {
                        // best-effort enrichment; never fail the analysis over it
                    }
                });
            }
            SiteSignals signals = signalExtractor.extract(lead, fetch);
            AnalysisJson ai = generate(lead, signals);
            LeadAnalysis saved = analyses.save(
                    new LeadAnalysis(organizationId, orgLeadId, lead.leadId(), ai, signals, gemini.model()));
            credit.capture(holdId);
            aiUsage.record(organizationId, "ANALYZE", gemini.model());
            return toView(saved);
        } catch (RuntimeException failure) {
            credit.release(holdId);
            log.info("Analysis failed for org-lead {} (credit refunded): {}", orgLeadId, failure.getMessage());
            throw failure instanceof AppException appException
                    ? appException
                    : AppException.upstream("Analysis failed.");
        }
    }

    // Prefer an explicit mailto: (most likely the real contact), then any plain address on the page.
    private static final Pattern MAILTO = Pattern.compile(
            "mailto:([A-Za-z0-9._%+\\-]+@[A-Za-z0-9.\\-]+\\.[A-Za-z]{2,})", Pattern.CASE_INSENSITIVE);
    private static final Pattern EMAIL = Pattern.compile(
            "[A-Za-z0-9._%+\\-]+@[A-Za-z0-9.\\-]+\\.[A-Za-z]{2,}");

    /** Pull a usable contact email out of fetched HTML, skipping asset filenames + placeholders. */
    static Optional<String> extractEmail(String html) {
        if (html == null || html.isBlank()) {
            return Optional.empty();
        }
        Matcher mailto = MAILTO.matcher(html);
        if (mailto.find()) {
            String candidate = clean(mailto.group(1));
            if (isPlausible(candidate)) {
                return Optional.of(candidate);
            }
        }
        Matcher any = EMAIL.matcher(html);
        while (any.find()) {
            String candidate = clean(any.group());
            if (isPlausible(candidate)) {
                return Optional.of(candidate);
            }
        }
        return Optional.empty();
    }

    private static String clean(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }

    private static boolean isPlausible(String email) {
        if (email.isBlank() || email.length() > 254) {
            return false;
        }
        // Drop image/asset filenames that match the email shape, and obvious placeholders.
        return !(email.endsWith(".png") || email.endsWith(".jpg") || email.endsWith(".jpeg")
                || email.endsWith(".gif") || email.endsWith(".svg") || email.endsWith(".webp")
                || email.contains("example.com") || email.contains("@2x") || email.contains("@3x")
                || email.contains("sentry") || email.contains("wixpress") || email.startsWith("u00"));
    }

    @Override
    public Optional<AnalysisView> latestAnalysis(UUID organizationId, UUID orgLeadId) {
        discovery.getLead(organizationId, orgLeadId)
                .orElseThrow(() -> AppException.notFound("Lead not found: " + orgLeadId));
        return analyses.findFirstByOrgLeadIdOrderByCreatedAtDesc(orgLeadId).map(AnalysisService::toView);
    }

    @Override
    public long analyzedLeadCount(UUID organizationId) {
        return analyses.countDistinctLeadsByOrganization(organizationId);
    }

    private AnalysisJson generate(LeadView lead, SiteSignals signals) {
        String prompt = buildPrompt(lead, signals);
        try {
            return parse(gemini.generateJson(prompt));
        } catch (AppException e) {
            throw e; // upstream/config error - retrying won't help
        } catch (Exception firstFailure) {
            try {
                return parse(gemini.generateJson(
                        prompt + "\n\nReturn ONLY valid JSON matching the schema. No prose, no code fences."));
            } catch (Exception secondFailure) {
                throw AppException.upstream("Gemini did not return valid analysis JSON.");
            }
        }
    }

    private AnalysisJson parse(String json) throws Exception {
        AnalysisJson parsed = objectMapper.readValue(json, AnalysisJson.class);
        if (parsed == null) {
            throw new IllegalStateException("Empty analysis");
        }
        return parsed;
    }

    private static String buildPrompt(LeadView lead, SiteSignals s) {
        // The angle pivots on whether they even have a website. With none, the OPPORTUNITY is the
        // whole story (they're invisible to online searchers); with one, it's what's costing them
        // customers. Either way: speak in customers/revenue, recommend what a DEVELOPER would build,
        // and quantify ONLY with the general, true industry facts below — never invent a number for
        // THIS business.
        String mission = s.hasWebsite()
                ? "They HAVE a website. Judge how well it actually wins customers (found on Google, trusted, easy"
                  + " to act on from a phone) and where it leaks business. Set opportunityScore by how much a"
                  + " developer could improve their customer flow."
                : "They have NO website at all — this is the biggest opportunity of all. They're effectively"
                  + " invisible to the many people who search online before they call or visit, so set"
                  + " websiteScore = 0, a LOW healthScore, and a HIGH opportunityScore (85-95). The gaps and"
                  + " recommendations should centre on getting them online: a fast, mobile-first site, a Google"
                  + " Business presence, and an easy way for customers to call/message/book.";
        return """
                You are a senior software consultant assessing a local business's online presence to find how a
                freelance web developer could help them win MORE CUSTOMERS. You get MEASURED FACTS from a crawler.
                %s

                Rules:
                - Speak in customers/revenue/trust, NOT tech jargon. Translate every technical fact into what it
                  costs them in real business.
                - Recommendations are concrete things a DEVELOPER can build/fix (a site, mobile speed, Google
                  Business Profile, online booking/contact, reviews) — each with a one-line rationale + S/M/L size.
                - You MAY reference AT MOST ONE of these GENERAL, true industry facts to make the stakes vivid —
                  framed as a general truth ("most people…"), NEVER as a precise number about THIS business:
                    * The vast majority of people look up a local business online before they call or visit.
                    * Most local searches happen on a phone, and people rarely scroll past the first results.
                    * A business with no website (or a slow/old one) is routinely skipped for a competitor that
                      looks current and is easy to contact.
                - Do NOT invent measured facts; where data is missing, lower confidence. Be specific, not generic.

                BUSINESS: %s | category: %s | %s, %s
                MEASURED FACTS:
                  website present: %s
                  https: %s
                  reachable: %s
                  has <title>: %s
                  has meta description: %s
                  has mobile viewport: %s
                  has schema.org markup: %s
                  page weight (KB): %d
                  social links found: %s

                Return ONLY a JSON object with EXACTLY these fields:
                {
                  "healthScore": 0-100,
                  "websiteScore": 0-100,
                  "seoScore": 0-100,
                  "mobileScore": 0-100,
                  "socialScore": 0-100,
                  "opportunityScore": 0-100,
                  "summary": "2-3 vivid sentences: where they stand and the customers they're leaving on the table",
                  "gaps": [{"severity": "high|medium|low", "text": "a specific way they're losing customers"}],
                  "recommendations": [{"solution": "what the developer builds", "rationale": "the customer/revenue win", "complexity": "S|M|L"}]
                }
                """
                .formatted(
                        mission,
                        nullToUnknown(lead.name()), nullToUnknown(lead.category()),
                        nullToUnknown(lead.city()), nullToUnknown(lead.country()),
                        s.hasWebsite(), s.https(), s.reachable(), s.hasTitle(), s.hasMetaDescription(),
                        s.hasViewport(), s.hasSchemaOrg(), s.pageWeightKb(), s.hasSocialLinks());
    }

    private static String nullToUnknown(String value) {
        return value == null || value.isBlank() ? "unknown" : value;
    }

    private static AnalysisView toView(LeadAnalysis analysis) {
        List<AnalysisView.Gap> gaps = analysis.getGaps() == null ? List.of()
                : analysis.getGaps().stream().map(g -> new AnalysisView.Gap(g.severity(), g.text())).toList();
        List<AnalysisView.Recommendation> recommendations = analysis.getRecommendations() == null ? List.of()
                : analysis.getRecommendations().stream()
                .map(r -> new AnalysisView.Recommendation(r.solution(), r.rationale(), r.complexity())).toList();
        return new AnalysisView(
                analysis.getHealthScore(), analysis.getWebsiteScore(), analysis.getSeoScore(),
                analysis.getMobileScore(), analysis.getSocialScore(), analysis.getOpportunityScore(),
                analysis.getSummary(), gaps, recommendations, analysis.getModel(), analysis.getCreatedAt());
    }
}
