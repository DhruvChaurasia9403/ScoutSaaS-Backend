package com.veloraa.acquisition.internal;

import com.veloraa.acquisition.api.OutreachStatus;
import com.veloraa.crm.api.CrmFacade;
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

    private final OutreachMessageRepository messages;
    private final GmailFacade gmail;
    private final FollowupFacade followups;
    private final CrmFacade crm;
    private final SuppressionFacade suppression;
    private final int lookbackDays;

    ReplySyncService(OutreachMessageRepository messages, GmailFacade gmail, FollowupFacade followups,
                     CrmFacade crm, SuppressionFacade suppression,
                     @Value("${veloraa.replysync.lookback-days:30}") int lookbackDays) {
        this.messages = messages;
        this.gmail = gmail;
        this.followups = followups;
        this.crm = crm;
        this.suppression = suppression;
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
        // Stop nudging and surface the reply first; mark the message replied last.
        followups.cancelForLead(message.getOrganizationId(), message.getOrgLeadId(), "reply");
        crm.recordReply(message.getOrganizationId(), message.getOrgLeadId(),
                "Reply received from " + reply.fromEmail());
        // "unsubscribe"/"stop" reply -> suppress across the whole platform, not just this org.
        if (looksLikeOptOut(reply.snippet())) {
            suppression.suppressGlobally(reply.fromEmail(), "OPT_OUT");
        }
        message.markReplied(reply.receivedAt());
        messages.save(message);
    }

    private static boolean looksLikeOptOut(String snippet) {
        if (snippet == null || snippet.isBlank()) {
            return false;
        }
        String lower = snippet.toLowerCase();
        return OPT_OUT_PHRASES.stream().anyMatch(lower::contains);
    }
}
