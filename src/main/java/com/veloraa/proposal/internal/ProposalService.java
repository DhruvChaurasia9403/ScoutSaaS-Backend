package com.veloraa.proposal.internal;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.veloraa.ai.api.GeminiClient;
import com.veloraa.aicost.api.AiUsageFacade;
import com.veloraa.credit.api.CreditFacade;
import com.veloraa.crm.api.CrmFacade;
import com.veloraa.discovery.api.DiscoveryFacade;
import com.veloraa.discovery.api.LeadStage;
import com.veloraa.discovery.api.LeadView;
import com.veloraa.intelligence.api.AnalysisView;
import com.veloraa.intelligence.api.IntelligenceFacade;
import com.veloraa.proposal.api.ProposalContent;
import com.veloraa.proposal.api.ProposalFacade;
import com.veloraa.proposal.api.ProposalStats;
import com.veloraa.proposal.api.ProposalStatus;
import com.veloraa.proposal.api.ProposalView;
import com.veloraa.proposal.api.PublicProposalView;
import com.veloraa.shared.error.AppException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * AI-generated project proposals grounded in the lead's analysis. Generation is
 * credit-gated exactly like analysis/outreach (hold 1 → capture on success, refund
 * on failure). The body is stored as JSON, edited freely, priced by the user, and
 * shared with the client via a public token.
 */
@Service
class ProposalService implements ProposalFacade {

    private static final Logger log = LoggerFactory.getLogger(ProposalService.class);
    private static final int PROPOSAL_COST = 1;
    private static final String DEFAULT_CURRENCY = "INR";

    private final DiscoveryFacade discovery;
    private final IntelligenceFacade intelligence;
    private final CreditFacade credit;
    private final GeminiClient gemini;
    private final AiUsageFacade aiUsage;
    private final ObjectMapper objectMapper;
    private final ProposalRepository proposals;
    private final CrmFacade crm;

    ProposalService(DiscoveryFacade discovery, IntelligenceFacade intelligence, CreditFacade credit,
                    GeminiClient gemini, AiUsageFacade aiUsage, ObjectMapper objectMapper,
                    ProposalRepository proposals, CrmFacade crm) {
        this.discovery = discovery;
        this.intelligence = intelligence;
        this.credit = credit;
        this.gemini = gemini;
        this.aiUsage = aiUsage;
        this.objectMapper = objectMapper;
        this.proposals = proposals;
        this.crm = crm;
    }

    @Override
    public ProposalView generate(UUID organizationId, UUID orgLeadId, UUID actorUserId) {
        LeadView lead = discovery.getLead(organizationId, orgLeadId)
                .orElseThrow(() -> AppException.notFound("Lead not found: " + orgLeadId));
        AnalysisView analysis = intelligence.latestAnalysis(organizationId, orgLeadId)
                .orElseThrow(() -> AppException.validation("Analyze the lead before creating a proposal."));
        aiUsage.enforceDailyLimit(organizationId);

        UUID holdId = credit.hold(organizationId, PROPOSAL_COST, "GENERATE_PROPOSAL", orgLeadId, null, actorUserId);
        try {
            ProposalJson draft = generateDraft(lead, analysis);
            ProposalContent content = new ProposalContent(draft.summary(), draft.problems(),
                    draft.scope(), draft.deliverables(), draft.timeline());
            String title = blankToDefault(draft.title(), "Proposal for " + nullToUnknown(lead.name()));

            Proposal saved = proposals.save(new Proposal(organizationId, orgLeadId, lead.leadId(),
                    title, writeContent(content), DEFAULT_CURRENCY, gemini.model()));
            credit.capture(holdId);
            aiUsage.record(organizationId, "PROPOSAL", gemini.model());
            return toView(saved);
        } catch (RuntimeException failure) {
            credit.release(holdId);
            log.info("Proposal generation failed for org-lead {} (credit refunded): {}",
                    orgLeadId, failure.getMessage());
            throw failure instanceof AppException appException
                    ? appException
                    : AppException.upstream("Proposal generation failed.");
        }
    }

    @Override
    public List<ProposalView> list(UUID organizationId, UUID orgLeadId) {
        discovery.getLead(organizationId, orgLeadId)
                .orElseThrow(() -> AppException.notFound("Lead not found: " + orgLeadId));
        return proposals.findByOrgLeadIdOrderByCreatedAtDesc(orgLeadId).stream().map(this::toView).toList();
    }

    @Override
    @Transactional
    public ProposalView update(UUID organizationId, UUID proposalId, String title,
                               ProposalContent content, long priceMinor, String currency) {
        if (title == null || title.isBlank()) {
            throw AppException.validation("Proposal title cannot be empty.");
        }
        if (content == null) {
            throw AppException.validation("Proposal content is required.");
        }
        if (priceMinor < 0) {
            throw AppException.validation("Price cannot be negative.");
        }
        Proposal proposal = proposals.findByIdAndOrganizationId(proposalId, organizationId)
                .orElseThrow(() -> AppException.notFound("Proposal not found: " + proposalId));
        proposal.edit(title.strip(), writeContent(content), priceMinor,
                currency == null || currency.isBlank() ? DEFAULT_CURRENCY : currency);
        return toView(proposal);
    }

    @Override
    @Transactional
    public ProposalView share(UUID organizationId, UUID proposalId) {
        Proposal proposal = proposals.findByIdAndOrganizationId(proposalId, organizationId)
                .orElseThrow(() -> AppException.notFound("Proposal not found: " + proposalId));
        proposal.share(UUID.randomUUID().toString().replace("-", ""));
        // Seamless pipeline: sharing a proposal advances the lead to PROPOSAL_SENT.
        // Best-effort so a stage-bump failure never rolls back the share/token mint.
        try {
            crm.autoAdvance(organizationId, proposal.getOrgLeadId(), LeadStage.PROPOSAL_SENT, null, "proposal shared");
        } catch (RuntimeException e) {
            log.warn("Pipeline auto-advance after proposal share failed for org-lead {}: {}",
                    proposal.getOrgLeadId(), e.toString());
        }
        return toView(proposal);
    }

    @Override
    @Transactional
    public ProposalView setStatus(UUID organizationId, UUID proposalId, ProposalStatus status) {
        Proposal proposal = proposals.findByIdAndOrganizationId(proposalId, organizationId)
                .orElseThrow(() -> AppException.notFound("Proposal not found: " + proposalId));
        proposal.setStatus(status);
        return toView(proposal);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<PublicProposalView> getByShareToken(String shareToken) {
        return proposals.findByShareToken(shareToken)
                .map(p -> new PublicProposalView(p.getTitle(), readContent(p.getContent()),
                        p.getPriceMinor(), p.getCurrency(), p.getStatus()));
    }

    @Override
    @Transactional(readOnly = true)
    public ProposalStats proposalStats(UUID organizationId) {
        long total = proposals.countByOrganizationId(organizationId);
        long sent = proposals.countByOrganizationIdAndStatusIn(organizationId,
                List.of(ProposalStatus.SENT, ProposalStatus.ACCEPTED, ProposalStatus.DECLINED));
        long accepted = proposals.countByOrganizationIdAndStatus(organizationId, ProposalStatus.ACCEPTED);
        return new ProposalStats(total, sent, accepted);
    }

    private ProposalJson generateDraft(LeadView lead, AnalysisView analysis) {
        String prompt = buildPrompt(lead, analysis);
        try {
            return parse(gemini.generateJson(prompt));
        } catch (AppException e) {
            throw e;
        } catch (Exception firstFailure) {
            try {
                return parse(gemini.generateJson(prompt + "\n\nReturn ONLY valid JSON. No prose, no code fences."));
            } catch (Exception secondFailure) {
                throw AppException.upstream("Gemini did not return a valid proposal.");
            }
        }
    }

    private ProposalJson parse(String json) throws Exception {
        ProposalJson parsed = objectMapper.readValue(json, ProposalJson.class);
        if (parsed == null || (parsed.summary() == null && (parsed.scope() == null || parsed.scope().isEmpty()))) {
            throw new IllegalStateException("Empty proposal");
        }
        return parsed;
    }

    private static String buildPrompt(LeadView lead, AnalysisView analysis) {
        String gaps = analysis.gaps() == null ? "" : analysis.gaps().stream()
                .limit(5).map(g -> "- " + g.text()).collect(Collectors.joining("\n"));
        return """
                You are an experienced software engineer writing a short, concrete project proposal to win
                this business as a client. Base it ENTIRELY on the audit below — reference real findings,
                do not invent metrics. Voice: plain, professional, specific; no marketing fluff, no
                exclamation marks.

                Return ONLY a JSON object:
                {"title": "<specific title naming the business>",
                 "summary": "<2-3 sentences: what you found and what you propose>",
                 "problems": ["<concrete problem from the audit>"],
                 "scope": [{"title": "<work item>", "detail": "<1-2 sentences>"}],
                 "deliverables": ["<tangible deliverable>"],
                 "timeline": "<a realistic phased timeline in 1-2 sentences>"}

                BUSINESS: %s | %s | %s
                AUDIT SUMMARY: %s
                DIGITAL HEALTH: %d/100
                KEY GAPS:
                %s
                """
                .formatted(
                        nullToUnknown(lead.name()), nullToUnknown(lead.category()), nullToUnknown(lead.city()),
                        analysis.summary() == null ? "(none)" : analysis.summary(),
                        analysis.healthScore(),
                        gaps.isBlank() ? "- (no specific gaps recorded)" : gaps);
    }

    private String writeContent(ProposalContent content) {
        try {
            return objectMapper.writeValueAsString(content);
        } catch (Exception e) {
            throw AppException.upstream("Could not serialize proposal content.");
        }
    }

    private ProposalContent readContent(String json) {
        try {
            return objectMapper.readValue(json, ProposalContent.class);
        } catch (Exception e) {
            // Defensive: never let one corrupt row break listing.
            return new ProposalContent(null, List.of(), List.of(), List.of(), null);
        }
    }

    private ProposalView toView(Proposal proposal) {
        return new ProposalView(proposal.getId(), proposal.getTitle(), readContent(proposal.getContent()),
                proposal.getPriceMinor(), proposal.getCurrency(), proposal.getModel(), proposal.getStatus(),
                proposal.getShareToken(), proposal.getSentAt(), proposal.getCreatedAt(), proposal.getUpdatedAt());
    }

    private static String nullToUnknown(String value) {
        return value == null || value.isBlank() ? "unknown" : value;
    }

    private static String blankToDefault(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value.strip();
    }

    /** Shape Gemini returns; mapped into {@link ProposalContent} + a title. */
    private record ProposalJson(
            String title,
            String summary,
            List<String> problems,
            List<ProposalContent.ScopeItem> scope,
            List<String> deliverables,
            String timeline) {
    }
}
