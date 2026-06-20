package com.veloraa.acquisition.internal;

import com.veloraa.acquisition.api.OutreachStatus;
import com.veloraa.alerts.api.AlertCategory;
import com.veloraa.alerts.api.AlertFacade;
import com.veloraa.alerts.api.AlertSeverity;
import com.veloraa.crm.api.CrmFacade;
import com.veloraa.discovery.api.DiscoveryFacade;
import com.veloraa.followup.api.FollowupFacade;
import com.veloraa.inbox.api.GmailFacade;
import com.veloraa.inbox.api.GmailFacade.ReplyInfo;
import com.veloraa.inbox.api.SuppressionFacade;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Detects replies to sent outreach by re-reading each thread from the sender's own
 * Gmail, then stops the follow-up sequence and notes the reply on the lead's CRM
 * timeline. Runs on a schedule (see {@link ReplySyncScheduler}).
 *
 * <p>Deliberately NOT {@code @Transactional}: it makes per-thread Gmail reads
 * (via {@link GmailFacade}) and then persists each outcome in its own short
 * operation — the same HTTP-outside-the-transaction shape the send/follow-up paths
 * use. Marking a message replied is done LAST so a mid-failure leaves it eligible
 * for the next run rather than silently dropped.
 */
@Service
class ReplySyncService {

    private static final Logger log = LoggerFactory.getLogger(ReplySyncService.class);

    private static final List<String> OPT_OUT_PHRASES = List.of(
            "unsubscribe", "stop emailing", "remove me", "opt out", "opt-out",
            "do not email", "don't email", "take me off", "leave me alone");

    // A bounce/NDR is identified by WHO it's from (the mail system, not a person). Kept strict so a
    // business's own auto-responder is never mistaken for a bounce (which would wipe their address).
    private static final List<String> BOUNCE_SENDERS = List.of(
            "mailer-daemon", "postmaster@", "mail delivery subsystem", "maildelivery");
    // ...or by the tell-tale phrases mail systems use for a permanent delivery failure.
    private static final List<String> BOUNCE_PHRASES = List.of(
            "address not found", "wasn't delivered", "was not delivered", "couldn't be delivered",
            "couldn't be found", "could not be found", "delivery status notification", "delivery has failed",
            "delivery to the following recipient failed", "undeliverable", "mail delivery failed",
            "user unknown", "no such user", "recipient address rejected", "mailbox unavailable",
            "does not exist", "domain couldn't be found", "550", "552", "553");

    private final OutreachMessageRepository messages;
    private final GmailFacade gmail;
    private final FollowupFacade followups;
    private final CrmFacade crm;
    private final SuppressionFacade suppression;
    private final DiscoveryFacade discovery;
    private final AlertFacade alerts;
    private final int lookbackDays;

    ReplySyncService(OutreachMessageRepository messages, GmailFacade gmail, FollowupFacade followups,
                     CrmFacade crm, SuppressionFacade suppression, DiscoveryFacade discovery, AlertFacade alerts,
                     @Value("${veloraa.replysync.lookback-days:30}") int lookbackDays) {
        this.messages = messages;
        this.gmail = gmail;
        this.followups = followups;
        this.crm = crm;
        this.suppression = suppression;
        this.discovery = discovery;
        this.alerts = alerts;
        this.lookbackDays = lookbackDays;
    }

    /** Re-check every recently-sent, unreplied thread for an inbound reply. */
    void syncReplies() {
        Instant cutoff = Instant.now().minus(lookbackDays, ChronoUnit.DAYS);
        List<OutreachMessage> candidates = messages
                .findTop200ByStatusAndGmailThreadIdIsNotNullAndSentAtAfterOrderBySentAtAsc(OutreachStatus.SENT, cutoff)
                .stream()
                .filter(m -> m.getSentByUserId() != null)
                .toList();
        if (candidates.isEmpty()) {
            return;
        }

        Map<UUID, List<OutreachMessage>> byUser = candidates.stream()
                .collect(Collectors.groupingBy(OutreachMessage::getSentByUserId));

        int detected = 0;
        for (Map.Entry<UUID, List<OutreachMessage>> entry : byUser.entrySet()) {
            Map<String, OutreachMessage> byThread = new HashMap<>();
            entry.getValue().forEach(m -> byThread.put(m.getGmailThreadId(), m));

            for (ReplyInfo reply : gmail.fetchThreadReplies(entry.getKey(), byThread.keySet())) {
                OutreachMessage message = byThread.get(reply.threadId());
                if (message == null || message.getSentAt() == null
                        || !reply.receivedAt().isAfter(message.getSentAt())) {
                    continue; // no match, or the "reply" predates our send (our own thread message)
                }
                try {
                    applyReply(message, reply);
                    detected++;
                } catch (RuntimeException e) {
                    log.warn("Could not apply detected reply for org-lead {}: {}",
                            message.getOrgLeadId(), e.getMessage());
                }
            }
        }
        if (detected > 0) {
            log.info("Reply-sync marked {} outreach thread(s) as replied.", detected);
        }
    }

    private void applyReply(OutreachMessage message, ReplyInfo reply) {
        if (looksLikeBounce(reply)) {
            applyBounce(message, reply);
        } else {
            applyGenuineReply(message, reply);
        }
    }

    /** A real human reply: stop nudging, advance the pipeline, surface the text, suppress on opt-out. */
    private void applyGenuineReply(OutreachMessage message, ReplyInfo reply) {
        followups.cancelForLead(message.getOrganizationId(), message.getOrgLeadId(), "reply");
        crm.recordReply(message.getOrganizationId(), message.getOrgLeadId(),
                "Reply received from " + reply.fromEmail());
        // "unsubscribe"/"stop" reply -> suppress across the whole platform, not just this org.
        if (looksLikeOptOut(reply.snippet())) {
            suppression.suppressGlobally(reply.fromEmail(), "OPT_OUT");
        }
        message.markReplied(reply.receivedAt(), reply.fromEmail(), reply.snippet());
        messages.save(message);
        alerts.toOrgMembers(message.getOrganizationId(), null, AlertCategory.OUTREACH, AlertSeverity.SUCCESS,
                "LEAD_REPLIED", "A lead replied", reply.fromEmail() + " replied to your outreach.", "/inbox");
    }

    /**
     * A delivery-failure notice (mailer-daemon), NOT a reply: never advance the pipeline. Stop the
     * sequence, kill the dead address everywhere (suppress the org + clear it from the shared pool so
     * no org wastes another send), note it on the timeline, and mark the message BOUNCED for the inbox.
     */
    private void applyBounce(OutreachMessage message, ReplyInfo reply) {
        UUID org = message.getOrganizationId();
        String deadAddress = (message.getSentTo() != null && !message.getSentTo().isBlank())
                ? message.getSentTo() : reply.fromEmail();
        followups.cancelForLead(org, message.getOrgLeadId(), "bounced");
        if (deadAddress != null && !deadAddress.isBlank()) {
            try {
                suppression.suppress(org, deadAddress, "BOUNCED");
            } catch (RuntimeException e) {
                log.debug("Suppress-on-bounce skipped for {}: {}", deadAddress, e.getMessage());
            }
            discovery.markEmailInvalid(message.getLeadId()); // confirmed undeliverable → clear for everyone
        }
        crm.recordBounce(org, message.getOrgLeadId(),
                "Email to " + deadAddress + " bounced (address/domain not found).");
        message.markBounced(reply.fromEmail(), reply.snippet());
        messages.save(message);
        alerts.toOrgMembers(org, null, AlertCategory.OUTREACH, AlertSeverity.WARNING, "LEAD_BOUNCED",
                "An email bounced", "Couldn't deliver to " + deadAddress + " — we've removed that address.", "/inbox");
    }

    private static boolean looksLikeBounce(ReplyInfo reply) {
        String from = reply.fromEmail() == null ? "" : reply.fromEmail().toLowerCase();
        if (BOUNCE_SENDERS.stream().anyMatch(from::contains)) {
            return true;
        }
        String snippet = reply.snippet() == null ? "" : reply.snippet().toLowerCase();
        return BOUNCE_PHRASES.stream().anyMatch(snippet::contains);
    }

    private static boolean looksLikeOptOut(String snippet) {
        if (snippet == null || snippet.isBlank()) {
            return false;
        }
        String lower = snippet.toLowerCase();
        return OPT_OUT_PHRASES.stream().anyMatch(lower::contains);
    }
}
