package com.veloraa.acquisition.api;

import com.veloraa.discovery.api.LeadStage;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * One conversation in the outbound inbox: a lead the org has drafted/sent outreach
 * to, plus every message in that thread. {@code status} is the thread's most-advanced
 * state (REPLIED &gt; SENT &gt; FAILED &gt; DRAFT) so the list can be sorted/badged at a glance.
 */
public record InboxThreadView(
        UUID orgLeadId,
        UUID leadId,
        String company,
        String category,
        String city,
        String contactEmail,
        String contactPhone,
        String website,
        LeadStage stage,
        OutreachStatus status,
        int messageCount,
        Instant lastActivityAt,
        Instant sentAt,
        Instant repliedAt,
        List<OutreachView> messages) {
}
