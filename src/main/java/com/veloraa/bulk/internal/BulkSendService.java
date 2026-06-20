package com.veloraa.bulk.internal;

import com.veloraa.acquisition.api.AcquisitionFacade;
import com.veloraa.acquisition.api.InboxThreadView;
import com.veloraa.acquisition.api.OutreachChannel;
import com.veloraa.acquisition.api.OutreachView;
import com.veloraa.alerts.api.AlertCategory;
import com.veloraa.alerts.api.AlertFacade;
import com.veloraa.alerts.api.AlertSeverity;
import com.veloraa.auth.api.UserDirectoryFacade;
import com.veloraa.bulk.api.BulkAudience;
import com.veloraa.bulk.api.BulkJobView;
import com.veloraa.bulk.api.BulkPreview;
import com.veloraa.credit.api.CreditFacade;
import com.veloraa.discovery.api.DiscoveryFacade;
import com.veloraa.discovery.api.LeadFilter;
import com.veloraa.discovery.api.LeadStage;
import com.veloraa.discovery.api.LeadView;
import com.veloraa.inbox.api.ContactPolicyFacade;
import com.veloraa.inbox.api.GmailFacade;
import com.veloraa.inbox.api.SuppressionFacade;
import com.veloraa.intelligence.api.IntelligenceFacade;
import com.veloraa.mail.api.NotificationFacade;
import com.veloraa.shared.error.AppException;
import com.veloraa.shared.error.ErrorCode;
import com.veloraa.shared.text.EmailAddresses;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Bulk auto-send: queues an org's contactable, not-yet-contacted leads and, in the
 * background, runs each through the existing analyze -> generate -> send pipeline
 * (which already handles credits, suppression, contact policy and the Gmail daily
 * cap). The user can close the tab; a scheduled worker drives the job, pausing when
 * the Gmail cap is hit or credits run low and resuming automatically.
 */
@Service
public class BulkSendService {

    private static final Logger log = LoggerFactory.getLogger(BulkSendService.class);

    private final BulkJobStore store;
    private final BulkProperties properties;
    private final DiscoveryFacade discovery;
    private final AcquisitionFacade acquisition;
    private final IntelligenceFacade intelligence;
    private final GmailFacade gmail;
    private final SuppressionFacade suppression;
    private final ContactPolicyFacade contactPolicy;
    private final CreditFacade credit;
    private final UserDirectoryFacade userDirectory;
    private final NotificationFacade notifications;
    private final AlertFacade alerts;

    BulkSendService(BulkJobStore store, BulkProperties properties, DiscoveryFacade discovery,
                    AcquisitionFacade acquisition, IntelligenceFacade intelligence, GmailFacade gmail,
                    SuppressionFacade suppression, ContactPolicyFacade contactPolicy, CreditFacade credit,
                    UserDirectoryFacade userDirectory, NotificationFacade notifications, AlertFacade alerts) {
        this.store = store;
        this.properties = properties;
        this.discovery = discovery;
        this.acquisition = acquisition;
        this.intelligence = intelligence;
        this.gmail = gmail;
        this.suppression = suppression;
        this.contactPolicy = contactPolicy;
        this.credit = credit;
        this.userDirectory = userDirectory;
        this.notifications = notifications;
        this.alerts = alerts;
    }

    // ---- API (called by the controller) ---------------------------------------

    public BulkPreview preview(UUID organizationId, UUID userId, BulkAudience audience) {
        Audit audit = audit(organizationId, audience);
        int limit = effectiveLimit(audience);
        int matching = audit.sendable().size();
        int eligible = Math.min(matching, limit);
        return new BulkPreview(eligible, matching, limit,
                eligible * properties.getCreditsPerLead(),
                gmail.status(userId).connected(), credit.balance(organizationId),
                audit.withoutEmail(), audit.alreadyEmailed());
    }

    public BulkJobView start(UUID organizationId, UUID userId, boolean notify, BulkAudience audience) {
        if (!properties.isEnabled()) {
            throw AppException.validation("Auto-send is currently disabled.");
        }
        if (store.hasActive(organizationId)) {
            throw AppException.conflict("A bulk send is already running for this workspace.");
        }
        if (!gmail.status(userId).connected()) {
            throw AppException.validation("Connect your Gmail before starting an auto-send.");
        }
        List<UUID> leadIds = audit(organizationId, audience).sendable().stream()
                .limit(effectiveLimit(audience))
                .toList();
        if (leadIds.isEmpty()) {
            throw AppException.validation("No contactable, un-contacted leads match those filters.");
        }
        return store.createJob(organizationId, userId, notify, leadIds);
    }

    public Optional<BulkJobView> latest(UUID organizationId) {
        return store.latestFor(organizationId);
    }

    public BulkJobView cancel(UUID organizationId, UUID jobId) {
        return store.cancel(organizationId, jobId);
    }

    /** The eligible (sendable) lead ids plus the breakdown of why the rest are excluded. */
    private record Audit(List<UUID> sendable, int withoutEmail, int alreadyEmailed) {
    }

    /**
     * Resolve who an audience targets: leads matching the filters that are still OPEN (not WON/LOST),
     * have an email, and haven't been emailed yet. Email + open + not-already-emailed are enforced here
     * (not in the DB filter) so we can also report how many were skipped for no email / already emailed.
     */
    private Audit audit(UUID organizationId, BulkAudience audience) {
        LeadFilter filter = new LeadFilter(
                audience.stage(), null, null,
                null, audience.hasWebsite(), null,
                audience.saved());
        Set<UUID> contacted = contactedLeadIds(organizationId);
        List<UUID> sendable = new ArrayList<>();
        int withoutEmail = 0;
        int alreadyEmailed = 0;
        for (LeadView lead : discovery.listLeadsMatching(organizationId, filter)) {
            if (lead.stage() == LeadStage.WON || lead.stage() == LeadStage.LOST) {
                continue; // never auto-email a closed lead
            }
            if (!EmailAddresses.isValid(lead.email())) {
                withoutEmail++; // missing OR not-deliverable junk — reachable only by phone/WhatsApp
            } else if (contacted.contains(lead.orgLeadId())) {
                alreadyEmailed++;
            } else {
                sendable.add(lead.orgLeadId());
            }
        }
        return new Audit(sendable, withoutEmail, alreadyEmailed);
    }

    /** Clamp the user's requested per-run cap to [1, maxBatch]; default to maxBatch when unset. */
    private int effectiveLimit(BulkAudience audience) {
        Integer requested = audience.limit();
        if (requested == null || requested <= 0) {
            return properties.getMaxBatch();
        }
        return Math.min(requested, properties.getMaxBatch());
    }

    /**
     * Org-lead ids that already have an outreach thread (= we've emailed them before).
     * NB: this is the real "contacted" signal — distinct from a lead being parked in the
     * CONTACTED pipeline column, which a user can set by hand without an email ever going out.
     */
    private Set<UUID> contactedLeadIds(UUID organizationId) {
        Set<UUID> contacted = new HashSet<>();
        for (InboxThreadView thread : acquisition.listInbox(organizationId)) {
            contacted.add(thread.orgLeadId());
        }
        return contacted;
    }

    // ---- worker ---------------------------------------------------------------

    @Scheduled(fixedDelayString = "${veloraa.bulk.tick-ms:60000}", initialDelayString = "${veloraa.bulk.initial-delay-ms:30000}")
    void tick() {
        if (!properties.isEnabled()) {
            return;
        }
        for (UUID jobId : store.activeJobIds()) {
            try {
                runJob(jobId);
            } catch (Exception e) {
                log.warn("Bulk job {} tick failed: {}", jobId, e.toString());
            }
        }
    }

    private void runJob(UUID jobId) {
        store.reclaimStaleSending(jobId);
        BulkJobStore.JobRun run = store.beginTick(jobId);
        if (run == null) {
            return;
        }
        if (!gmail.status(run.userId()).connected()) {
            store.pause(jobId, "GMAIL_DISCONNECTED");
            return;
        }
        int sentToday = run.sentToday();
        for (int processed = 0; processed < properties.getBatchPerTick(); processed++) {
            if (sentToday >= properties.getDailySendCap()) {
                store.pause(jobId, "DAILY_CAP");
                return;
            }
            if (credit.balance(run.organizationId()) < properties.getCreditsPerLead()) {
                store.pause(jobId, "INSUFFICIENT_CREDITS");
                return;
            }
            BulkJobStore.Claim claim = store.claimNext(jobId);
            if (claim == null) {
                break; // nothing left to do
            }
            Outcome outcome = processItem(run, claim.orgLeadId());
            switch (outcome.kind()) {
                case SENT -> {
                    store.recordSent(jobId, claim.itemId());
                    sentToday++;
                }
                case SKIPPED -> store.recordSkipped(jobId, claim.itemId(), outcome.detail());
                case FAILED -> store.recordFailed(jobId, claim.itemId(), outcome.detail());
                case PAUSE -> {
                    store.requeueAndPause(jobId, claim.itemId(), outcome.detail());
                    return;
                }
            }
        }
        BulkJobStore.FinishResult finish = store.finishIfDone(jobId);
        if (finish.finished()) {
            int sent = finish.sent();
            int skipped = finish.skipped();
            int failed = finish.failed();
            // The in-app notification ALWAYS fires on completion — it's the reliable record (and the
            // email may be off, or paused/undelivered). The email is gated by the user's "email me" choice.
            alerts.toUser(run.userId(), run.organizationId(), AlertCategory.OUTREACH,
                    failed > 0 ? AlertSeverity.WARNING : AlertSeverity.SUCCESS, "BULK_COMPLETE",
                    "Auto-send finished",
                    sent + " sent" + (skipped > 0 ? ", " + skipped + " skipped" : "")
                            + (failed > 0 ? ", " + failed + " failed" : "") + ".", "/inbox");
            if (finish.shouldNotify()) {
                userDirectory.findContact(run.userId()).ifPresent(contact ->
                        notifications.sendBulkComplete(contact.email(), contact.name(), sent, skipped, failed));
            }
        }
    }

    /** Process one lead via the standard pipeline. Never throws (maps everything to an Outcome). */
    private Outcome processItem(BulkJobStore.JobRun run, UUID orgLeadId) {
        UUID org = run.organizationId();
        LeadView lead = discovery.getLead(org, orgLeadId).orElse(null);
        if (lead == null || !EmailAddresses.isValid(lead.email())) {
            return Outcome.skipped("no usable email");
        }
        if (suppression.isSuppressed(org, lead.email())) {
            return Outcome.skipped("suppressed");
        }
        if (contactPolicy.statusFor(lead.leadId(), org).blocked()) {
            return Outcome.skipped("contact cooldown");
        }
        try {
            if (intelligence.latestAnalysis(org, orgLeadId).isEmpty()) {
                intelligence.analyze(org, orgLeadId, run.userId());
            }
            OutreachView draft = acquisition.generate(org, orgLeadId, OutreachChannel.EMAIL, run.userId());
            acquisition.send(org, orgLeadId, draft.id(), run.userId());
            return Outcome.sent();
        } catch (AppException e) {
            ErrorCode code = e.code();
            if (code == ErrorCode.RATE_LIMITED) {
                return Outcome.pause("DAILY_CAP");
            }
            if (code == ErrorCode.INSUFFICIENT_CREDITS) {
                return Outcome.pause("INSUFFICIENT_CREDITS");
            }
            if (code == ErrorCode.CONFLICT) {
                return Outcome.skipped("blocked: " + e.getMessage());
            }
            return Outcome.failed(e.getMessage());
        } catch (Exception e) {
            return Outcome.failed("error");
        }
    }

    private enum Kind {
        SENT, SKIPPED, FAILED, PAUSE
    }

    private record Outcome(Kind kind, String detail) {
        static Outcome sent() {
            return new Outcome(Kind.SENT, null);
        }

        static Outcome skipped(String detail) {
            return new Outcome(Kind.SKIPPED, detail);
        }

        static Outcome failed(String detail) {
            return new Outcome(Kind.FAILED, detail);
        }

        static Outcome pause(String reason) {
            return new Outcome(Kind.PAUSE, reason);
        }
    }
}
