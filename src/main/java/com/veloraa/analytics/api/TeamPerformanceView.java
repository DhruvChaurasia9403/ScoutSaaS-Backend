package com.veloraa.analytics.api;

import java.util.List;
import java.util.UUID;

/**
 * Team performance dashboard for Agency/Scale workspace owners: the org-wide funnel plus a
 * per-member breakdown of who is actually driving outreach and spend.
 */
public record TeamPerformanceView(DashboardView dashboard, List<MemberPerformance> members) {

    /**
     * One team member's contribution.
     *
     * @param replyRatePct replies / sent as a whole-number percent (0 when nothing sent)
     * @param creditsUsed  credits this member has consumed (analyze/generate) in the workspace
     * @param monthlyCap   the member's rolling-30-day credit cap, or null when uncapped
     */
    public record MemberPerformance(
            UUID userId,
            String name,
            String email,
            String role,
            boolean gmailConnected,
            String gmailEmail,
            long sent,
            long replied,
            int replyRatePct,
            long creditsUsed,
            Integer monthlyCap) {
    }
}
