package com.veloraa.acquisition.internal;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.veloraa.acquisition.api.AcquisitionFacade;
import com.veloraa.acquisition.api.InboxThreadView;
import com.veloraa.acquisition.api.OutreachChannel;
import com.veloraa.acquisition.api.OutreachStats;
import com.veloraa.acquisition.api.OutreachStatus;
import com.veloraa.acquisition.api.OutreachView;
import com.veloraa.ai.api.GeminiClient;
import com.veloraa.aicost.api.AiUsageFacade;
import com.veloraa.auth.api.UserDirectoryFacade;
import com.veloraa.inbox.api.ContactPolicyFacade;
import com.veloraa.inbox.api.GmailFacade;
import com.veloraa.inbox.api.SuppressionFacade;
import com.veloraa.credit.api.CreditFacade;
import com.veloraa.crm.api.CrmFacade;
import com.veloraa.discovery.api.DiscoveryFacade;
import com.veloraa.discovery.api.LeadStage;
import com.veloraa.discovery.api.LeadView;
import com.veloraa.subscription.api.Feature;
import com.veloraa.subscription.api.SubscriptionFacade;
import com.veloraa.intelligence.api.AnalysisView;
import com.veloraa.intelligence.api.IntelligenceFacade;
import com.veloraa.shared.error.AppException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Generates outreach drafts, grounded in the lead's latest analysis, in the
 * "experienced engineer" voice. Credit-gated like analysis: hold 1, capture on
 * success, release (refund) on any failure.
 */
@Service
class AcquisitionService implements AcquisitionFacade {

    private static final Logger log = LoggerFactory.getLogger(AcquisitionService.class);
    private static final int OUTREACH_COST = 1;

    private final DiscoveryFacade discovery;
    private final IntelligenceFacade intelligence;
    private final CreditFacade credit;
    private final GeminiClient gemini;
    private final AiUsageFacade aiUsage;
    private final GmailFacade gmail;
    private final SuppressionFacade suppression;
    private final ContactPolicyFacade contactPolicy;
    private final ObjectMapper objectMapper;
    private final OutreachMessageRepository messages;
    private final UserDirectoryFacade userDirectory;
    private final CrmFacade crm;
    private final SubscriptionFacade subscriptions;

    AcquisitionService(DiscoveryFacade discovery, IntelligenceFacade intelligence, CreditFacade credit,
                       GeminiClient gemini, AiUsageFacade aiUsage, GmailFacade gmail, SuppressionFacade suppression,
                       ContactPolicyFacade contactPolicy, ObjectMapper objectMapper,
                       OutreachMessageRepository messages, UserDirectoryFacade userDirectory, CrmFacade crm,
                       SubscriptionFacade subscriptions) {
        this.discovery = discovery;
        this.intelligence = intelligence;
        this.credit = credit;
        this.gemini = gemini;
        this.aiUsage = aiUsage;
        this.gmail = gmail;
        this.suppression = suppression;
        this.contactPolicy = contactPolicy;
        this.objectMapper = objectMapper;
        this.messages = messages;
        this.userDirectory = userDirectory;
        this.crm = crm;
        this.subscriptions = subscriptions;
    }

    @Override
    public OutreachView generate(UUID organizationId, UUID orgLeadId, OutreachChannel channel, UUID actorUserId) {
        LeadView lead = discovery.getLead(organizationId, orgLeadId)
                .orElseThrow(() -> AppException.notFound("Lead not found: " + orgLeadId));
        AnalysisView analysis = intelligence.latestAnalysis(organizationId, orgLeadId)
                .orElseThrow(() -> AppException.validation("Analyze the lead before generating outreach."));
        aiUsage.enforceDailyLimit(organizationId);

        // The signed-in user's display name — used as the outreach sign-off.
        String senderName = userDirectory.findContact(actorUserId)
                .map(UserDirectoryFacade.UserContact::name).orElse(null);

        UUID holdId = credit.hold(organizationId, OUTREACH_COST, "GENERATE_OUTREACH", orgLeadId, null);
        try {
            OutreachJson draft = generateDraft(channel, lead, analysis, senderName);
            if (draft.body() == null || draft.body().isBlank()) {
                throw AppException.upstream("Outreach generation returned an empty message.");
            }
            OutreachMessage saved = messages.save(new OutreachMessage(
                    organizationId, orgLeadId, lead.leadId(), channel,
                    blankToNull(draft.subject()), draft.body(), gemini.model()));
            credit.capture(holdId);
            aiUsage.record(organizationId, "OUTREACH", gemini.model());
            return toView(saved);
        } catch (RuntimeException failure) {
            credit.release(holdId);
            log.info("Outreach generation failed for org-lead {} (credit refunded): {}",
                    orgLeadId, failure.getMessage());
            throw failure instanceof AppException appException
                    ? appException
                    : AppException.upstream("Outreach generation failed.");
        }
    }

    @Override
    public List<OutreachView> list(UUID organizationId, UUID orgLeadId) {
        discovery.getLead(organizationId, orgLeadId)
                .orElseThrow(() -> AppException.notFound("Lead not found: " + orgLeadId));
        return messages.findByOrgLeadIdOrderByCreatedAtDesc(orgLeadId).stream()
                .map(AcquisitionService::toView).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<InboxThreadView> listInbox(UUID organizationId) {
        List<OutreachMessage> all = messages.findByOrganizationIdOrderByUpdatedAtDesc(organizationId);
        if (all.isEmpty()) {
            return List.of();
        }
        // Group by lead, preserving most-recent-activity order from the query.
        LinkedHashMap<UUID, List<OutreachMessage>> byLead = new LinkedHashMap<>();
        for (OutreachMessage message : all) {
            byLead.computeIfAbsent(message.getOrgLeadId(), k -> new ArrayList<>()).add(message);
        }
        Map<UUID, LeadView> leadsByOrgLeadId = discovery.listLeadsByIds(organizationId, byLead.keySet()).stream()
                .collect(Collectors.toMap(LeadView::orgLeadId, Function.identity()));

        List<InboxThreadView> threads = new ArrayList<>();
        for (Map.Entry<UUID, List<OutreachMessage>> entry : byLead.entrySet()) {
            LeadView lead = leadsByOrgLeadId.get(entry.getKey());
            if (lead != null) {
                threads.add(toThread(lead, entry.getValue()));
            }
        }
        return threads;
    }

    @Override
    @Transactional(readOnly = true)
    public OutreachStats outreachStats(UUID organizationId) {
        List<OutreachStatus> sentish = List.of(OutreachStatus.SENT, OutreachStatus.REPLIED);
        long sent = messages.countByOrganizationIdAndStatusIn(organizationId, sentish);
        long replied = messages.countByOrganizationIdAndStatusIn(organizationId, List.of(OutreachStatus.REPLIED));
        long contactedLeads = messages.countDistinctOrgLeadsByStatusIn(organizationId, sentish);
        return new OutreachStats(sent, replied, contactedLeads);
    }

    @Override
    @Transactional
    public OutreachView update(UUID organizationId, UUID messageId, String subject, String body) {
        if (body == null || body.isBlank()) {
            throw AppException.validation("Message body cannot be empty.");
        }
        OutreachMessage message = messages.findByIdAndOrganizationId(messageId, organizationId)
                .orElseThrow(() -> AppException.notFound("Draft not found: " + messageId));
        message.editContent(blankToNull(subject), body);
        return toView(message);
    }

    @Override
    @Transactional
    public OutreachView send(UUID organizationId, UUID orgLeadId, UUID messageId, UUID actorUserId) {
        OutreachMessage message = messages.findByIdAndOrganizationId(messageId, organizationId)
                .orElseThrow(() -> AppException.notFound("Draft not found: " + messageId));
        if (!message.getOrgLeadId().equals(orgLeadId)) {
            throw AppException.notFound("Draft does not belong to this lead.");
        }
        if (message.getStatus() == OutreachStatus.SENT) {
            throw AppException.conflict("This draft has already been sent.");
        }
        LeadView lead = discovery.getLead(organizationId, orgLeadId)
                .orElseThrow(() -> AppException.notFound("Lead not found: " + orgLeadId));
        if (lead.email() == null || lead.email().isBlank()) {
            throw AppException.validation("This lead has no email address to send to.");
        }
        if (!subscriptions.entitled(organizationId, Feature.GMAIL_SEND)) {
            throw AppException.forbidden("Sending from Gmail is a paid feature — upgrade your plan to send outreach.");
        }
        if (suppression.isSuppressed(organizationId, lead.email())) {
            throw AppException.conflict("This recipient is on your suppression list (opted out).");
        }
        // Cross-org guard: don't let the shared lead pool flood one business owner.
        contactPolicy.assertCanContact(lead.leadId(), organizationId);

        String subject = message.getSubject() != null ? message.getSubject() : "Quick note";
        // sendAs enforces the per-Gmail-account daily cap and requires a connected account.
        GmailFacade.SendResult sent = gmail.sendAs(actorUserId, lead.email(), subject, message.getBody());
        message.markSent(sent.messageId(), sent.threadId(), lead.email(), actorUserId);
        contactPolicy.recordContact(lead.leadId(), organizationId);
        // Seamless pipeline: a sent outreach moves the lead out of NEW into CONTACTED.
        // Best-effort — the email is already physically sent, so a stage-bump hiccup must
        // never roll back this @Transactional method (that would risk a duplicate send on retry).
        try {
            crm.autoAdvance(organizationId, orgLeadId, LeadStage.CONTACTED, actorUserId, "outreach sent");
        } catch (RuntimeException e) {
            log.warn("Pipeline auto-advance after send failed for org-lead {}: {}", orgLeadId, e.toString());
        }
        return toView(message);
    }

    private OutreachJson generateDraft(OutreachChannel channel, LeadView lead, AnalysisView analysis,
                                       String senderName) {
        String prompt = buildPrompt(channel, lead, analysis, senderName);
        try {
            return parse(gemini.generateJson(prompt));
        } catch (AppException e) {
            throw e;
        } catch (Exception firstFailure) {
            try {
                return parse(gemini.generateJson(prompt + "\n\nReturn ONLY valid JSON. No prose, no code fences."));
            } catch (Exception secondFailure) {
                throw AppException.upstream("Gemini did not return a valid outreach draft.");
            }
        }
    }

    private OutreachJson parse(String json) throws Exception {
        OutreachJson parsed = objectMapper.readValue(json, OutreachJson.class);
        if (parsed == null) {
            throw new IllegalStateException("Empty draft");
        }
        return parsed;
    }

    private static String buildPrompt(OutreachChannel channel, LeadView lead, AnalysisView analysis,
                                      String senderName) {
        String gaps = analysis.gaps() == null ? "" : analysis.gaps().stream()
                .limit(3).map(g -> "- " + g.text()).collect(Collectors.joining("\n"));
        String signOff = (senderName == null || senderName.isBlank())
                ? "Close with a simple, professional sign-off."
                : "Sign off as \"" + senderName + "\" on the final signature line (use this exact name).";
        return """
                You are an experienced software engineer who personally reviewed this business's web
                presence. Write a %s outreach message to them. Reference 2-3 CONCRETE findings from the
                audit below. Explain what is missing, why it costs them business, and what you would build.
                Rules: plain, professional tone; no marketing superlatives; do NOT open with "I hope this
                finds you well"; no exclamation marks. %s End with exactly one low-friction question. %s

                BUSINESS: %s | %s | %s
                AUDIT SUMMARY: %s
                DIGITAL HEALTH: %d/100
                KEY GAPS:
                %s

                Return ONLY a JSON object: {"subject": "<subject line, or empty string for non-email>", "body": "<the message>"}
                """
                .formatted(
                        channel.name().toLowerCase(), lengthRule(channel), signOff,
                        nullToUnknown(lead.name()), nullToUnknown(lead.category()), nullToUnknown(lead.city()),
                        analysis.summary() == null ? "(none)" : analysis.summary(),
                        analysis.healthScore(),
                        gaps.isBlank() ? "- (no specific gaps recorded)" : gaps);
    }

    private static String lengthRule(OutreachChannel channel) {
        return switch (channel) {
            case EMAIL -> "Keep the body under 140 words and include a concise, specific subject line.";
            case LINKEDIN -> "Keep it under 70 words. Leave the subject empty.";
            case WHATSAPP -> "Keep it under 50 words and conversational. Leave the subject empty.";
        };
    }

    private static InboxThreadView toThread(LeadView lead, List<OutreachMessage> msgs) {
        List<OutreachView> views = msgs.stream().map(AcquisitionService::toView).toList();
        return new InboxThreadView(
                lead.orgLeadId(),
                lead.leadId(),
                lead.name(),
                lead.category(),
                lead.city(),
                lead.email(),
                lead.phone(),
                lead.website(),
                lead.stage(),
                threadStatus(msgs),
                msgs.size(),
                latest(msgs, OutreachMessage::getUpdatedAt),
                latest(msgs, OutreachMessage::getSentAt),
                latest(msgs, OutreachMessage::getRepliedAt),
                views);
    }

    /** The most-advanced status across a thread's messages: REPLIED > SENT > FAILED > DRAFT. */
    private static OutreachStatus threadStatus(List<OutreachMessage> msgs) {
        boolean replied = false, sent = false, failed = false;
        for (OutreachMessage message : msgs) {
            switch (message.getStatus()) {
                case REPLIED -> replied = true;
                case SENT -> sent = true;
                case FAILED -> failed = true;
                case DRAFT -> { /* lowest priority */ }
            }
        }
        if (replied) return OutreachStatus.REPLIED;
        if (sent) return OutreachStatus.SENT;
        if (failed) return OutreachStatus.FAILED;
        return OutreachStatus.DRAFT;
    }

    private static Instant latest(List<OutreachMessage> msgs, Function<OutreachMessage, Instant> field) {
        return msgs.stream().map(field).filter(java.util.Objects::nonNull).max(Comparator.naturalOrder()).orElse(null);
    }

    private static OutreachView toView(OutreachMessage message) {
        return new OutreachView(message.getId(), message.getChannel(), message.getSubject(),
                message.getBody(), message.getModel(), message.isEdited(),
                message.getStatus(), message.getSentAt(), message.getRepliedAt(),
                message.getCreatedAt(), message.getUpdatedAt());
    }

    private static String nullToUnknown(String value) {
        return value == null || value.isBlank() ? "unknown" : value;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }
}
