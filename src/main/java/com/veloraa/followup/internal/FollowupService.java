package com.veloraa.followup.internal;

import com.veloraa.discovery.api.DiscoveryFacade;
import com.veloraa.discovery.api.LeadView;
import com.veloraa.followup.api.FollowupFacade;
import com.veloraa.followup.api.FollowupStatus;
import com.veloraa.followup.api.SequenceView;
import com.veloraa.followup.api.StepStatus;
import com.veloraa.followup.api.StepView;
import com.veloraa.inbox.api.ContactPolicyFacade;
import com.veloraa.inbox.api.GmailFacade;
import com.veloraa.inbox.api.SuppressionFacade;
import com.veloraa.shared.error.AppException;
import com.veloraa.subscription.api.Feature;
import com.veloraa.subscription.api.SubscriptionFacade;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Day 3 / 7 / 14 follow-up nudges sent from the user's own Gmail. Sequences
 * auto-cancel when CRM moves the lead out of the active pipeline (and later, on
 * reply once reply-sync lands). Steps that can't send (no Gmail, suppressed, over
 * the daily cap) are skipped, not retried, so a sequence always drains.
 */
@Service
class FollowupService implements FollowupFacade {

    private static final Logger log = LoggerFactory.getLogger(FollowupService.class);

    private record Template(int offsetDays, String subject, String body) {
    }

    private static final Template[] TEMPLATES = {
            new Template(3, "Following up - %s",
                    "Hi, I'm following up on my note about %s's website. Did you get a chance to look? "
                            + "Happy to share a quick, specific plan."),
            new Template(7, "Re: %s's website",
                    "Circling back once more - I put together a couple of concrete ideas for %s. "
                            + "Worth a 10-minute chat?"),
            new Template(14, "Last note - %s",
                    "I'll stop here so I'm not a bother. If improving %s's web presence ever becomes a "
                            + "priority, I'm one reply away."),
    };

    private final DiscoveryFacade discovery;
    private final GmailFacade gmail;
    private final SuppressionFacade suppression;
    private final ContactPolicyFacade contactPolicy;
    private final FollowupSequenceRepository sequences;
    private final FollowupStepRepository steps;
    private final SubscriptionFacade subscriptions;

    FollowupService(DiscoveryFacade discovery, GmailFacade gmail, SuppressionFacade suppression,
                    ContactPolicyFacade contactPolicy, FollowupSequenceRepository sequences,
                    FollowupStepRepository steps, SubscriptionFacade subscriptions) {
        this.discovery = discovery;
        this.gmail = gmail;
        this.suppression = suppression;
        this.contactPolicy = contactPolicy;
        this.sequences = sequences;
        this.steps = steps;
        this.subscriptions = subscriptions;
    }

    @Override
    @Transactional
    public SequenceView startSequence(UUID organizationId, UUID orgLeadId, UUID actorUserId) {
        LeadView lead = discovery.getLead(organizationId, orgLeadId)
                .orElseThrow(() -> AppException.notFound("Lead not found: " + orgLeadId));

        Optional<FollowupSequence> active = sequences.findByOrganizationIdAndOrgLeadIdAndStatus(
                organizationId, orgLeadId, FollowupStatus.ACTIVE);
        if (active.isPresent()) {
            return toView(active.get());
        }

        if (!subscriptions.entitled(organizationId, Feature.FOLLOWUPS)) {
            throw AppException.forbidden("Automated follow-ups are a Pro feature — upgrade to enable sequences.");
        }
        // A new sequence queues 3 more emails — respect the cross-org contact guard before starting.
        contactPolicy.assertCanContact(lead.leadId(), organizationId);

        FollowupSequence sequence = sequences.save(new FollowupSequence(organizationId, orgLeadId, actorUserId));
        Instant now = Instant.now();
        for (int i = 0; i < TEMPLATES.length; i++) {
            steps.save(new FollowupStep(sequence.getId(), i, now.plus(TEMPLATES[i].offsetDays(), ChronoUnit.DAYS)));
        }
        return toView(sequence);
    }

    @Override
    @Transactional
    public void cancelForLead(UUID organizationId, UUID orgLeadId, String reason) {
        sequences.findByOrganizationIdAndOrgLeadIdAndStatus(organizationId, orgLeadId, FollowupStatus.ACTIVE)
                .ifPresent(sequence -> {
                    sequence.cancel();
                    steps.findBySequenceIdOrderByStepOrder(sequence.getId()).forEach(step -> {
                        if (step.getStatus() == StepStatus.PENDING) {
                            step.cancel();
                        }
                    });
                    log.info("Cancelled follow-up sequence for org-lead {} ({})", orgLeadId, reason);
                });
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<SequenceView> getSequence(UUID organizationId, UUID orgLeadId) {
        return sequences.findFirstByOrganizationIdAndOrgLeadIdOrderByCreatedAtDesc(organizationId, orgLeadId)
                .map(this::toView);
    }

    /** Send every due, pending step whose sequence is still active. Invoked by the scheduler. */
    void runDueSteps() {
        for (FollowupStep step : steps.findByStatusAndRunAtLessThanEqual(StepStatus.PENDING, Instant.now())) {
            FollowupSequence sequence = sequences.findById(step.getSequenceId()).orElse(null);
            if (sequence == null || sequence.getStatus() != FollowupStatus.ACTIVE) {
                continue;
            }
            processStep(step, sequence);
            finalizeIfComplete(sequence.getId());
        }
    }

    private void processStep(FollowupStep step, FollowupSequence sequence) {
        LeadView lead = discovery.getLead(sequence.getOrganizationId(), sequence.getOrgLeadId()).orElse(null);
        if (lead == null || lead.email() == null || lead.email().isBlank()
                || suppression.isSuppressed(sequence.getOrganizationId(), lead.email())) {
            updateStep(step.getId(), false);
            return;
        }
        Template template = TEMPLATES[Math.min(step.getStepOrder(), TEMPLATES.length - 1)];
        String company = lead.name() != null && !lead.name().isBlank() ? lead.name() : "your business";
        try {
            gmail.sendAs(sequence.getActorUserId(), lead.email(),
                    template.subject().formatted(company), template.body().formatted(company));
            updateStep(step.getId(), true);
            contactPolicy.recordContact(lead.leadId(), sequence.getOrganizationId());
        } catch (RuntimeException e) {
            log.warn("Follow-up step {} could not send (skipping): {}", step.getId(), e.getMessage());
            updateStep(step.getId(), false);
        }
    }

    private void updateStep(UUID stepId, boolean sent) {
        steps.findById(stepId).ifPresent(step -> {
            if (sent) {
                step.markSent();
            } else {
                step.markSkipped();
            }
            steps.save(step);
        });
    }

    private void finalizeIfComplete(UUID sequenceId) {
        if (steps.countBySequenceIdAndStatus(sequenceId, StepStatus.PENDING) == 0) {
            sequences.findById(sequenceId).ifPresent(sequence -> {
                if (sequence.getStatus() == FollowupStatus.ACTIVE) {
                    sequence.markDone();
                    sequences.save(sequence);
                }
            });
        }
    }

    private SequenceView toView(FollowupSequence sequence) {
        List<StepView> stepViews = steps.findBySequenceIdOrderByStepOrder(sequence.getId()).stream()
                .map(s -> new StepView(s.getStepOrder(), s.getRunAt(), s.getStatus(), s.getSentAt()))
                .toList();
        return new SequenceView(sequence.getId(), sequence.getStatus(), stepViews);
    }
}
