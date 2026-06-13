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
import java.util.Optional;
import java.util.UUID;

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

        UUID holdId = credit.hold(organizationId, ANALYSIS_COST, "ANALYZE_LEAD", orgLeadId, null);
        try {
            SiteFetcher.FetchResult fetch = siteFetcher.fetch(lead.website());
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
        return """
                You are a senior software consultant auditing a small business's digital presence to find
                software opportunities. You are given MEASURED FACTS collected by a crawler. Do not invent
                facts; where data is missing, lower your confidence. Be specific and conservative.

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
                  "summary": "2-3 sentence plain assessment",
                  "gaps": [{"severity": "high|medium|low", "text": "specific gap"}],
                  "recommendations": [{"solution": "what to build", "rationale": "why", "complexity": "S|M|L"}]
                }
                """
                .formatted(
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
