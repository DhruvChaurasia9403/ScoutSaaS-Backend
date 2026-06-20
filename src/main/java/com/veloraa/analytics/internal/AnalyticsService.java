package com.veloraa.analytics.internal;

import com.veloraa.acquisition.api.AcquisitionFacade;
import com.veloraa.acquisition.api.OutreachStats;
import com.veloraa.analytics.api.AnalyticsFacade;
import com.veloraa.analytics.api.DashboardView;
import com.veloraa.analytics.api.FunnelView;
import com.veloraa.analytics.api.ProposalSummary;
import com.veloraa.analytics.api.TeamPerformanceView;
import com.veloraa.auth.api.UserDirectoryFacade;
import com.veloraa.credit.api.CreditFacade;
import com.veloraa.discovery.api.DiscoveryFacade;
import com.veloraa.discovery.api.LeadStage;
import com.veloraa.discovery.api.LeadStats;
import com.veloraa.inbox.api.GmailFacade;
import com.veloraa.inbox.api.GmailStatus;
import com.veloraa.intelligence.api.IntelligenceFacade;
import com.veloraa.org.api.OrgFacade;
import com.veloraa.org.api.OrgMemberView;
import com.veloraa.proposal.api.ProposalFacade;
import com.veloraa.proposal.api.ProposalStats;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Composes the dashboard purely from each module's stats facade — analytics never
 * touches another module's tables, keeping module boundaries intact.
 */
@Service
class AnalyticsService implements AnalyticsFacade {

    private final DiscoveryFacade discovery;
    private final IntelligenceFacade intelligence;
    private final AcquisitionFacade acquisition;
    private final ProposalFacade proposals;
    private final CreditFacade credit;
    private final OrgFacade orgs;
    private final UserDirectoryFacade users;
    private final GmailFacade gmail;

    AnalyticsService(DiscoveryFacade discovery, IntelligenceFacade intelligence, AcquisitionFacade acquisition,
                     ProposalFacade proposals, CreditFacade credit, OrgFacade orgs, UserDirectoryFacade users,
                     GmailFacade gmail) {
        this.discovery = discovery;
        this.intelligence = intelligence;
        this.acquisition = acquisition;
        this.proposals = proposals;
        this.credit = credit;
        this.orgs = orgs;
        this.users = users;
        this.gmail = gmail;
    }

    @Override
    public DashboardView dashboard(UUID organizationId) {
        LeadStats leads = discovery.leadStats(organizationId);
        long analyzed = intelligence.analyzedLeadCount(organizationId);
        OutreachStats outreach = acquisition.outreachStats(organizationId);
        ProposalStats proposalStats = proposals.proposalStats(organizationId);

        long won = leads.byStage().getOrDefault(LeadStage.WON, 0L);
        // "Contacted" = leads that have reached the CONTACTED milestone or beyond in the pipeline.
        // This counts BOTH leads we actually emailed (a send auto-advances NEW -> CONTACTED) AND leads
        // the user marked contacted by hand on the board — so the funnel never contradicts the kanban
        // columns the user is looking at. (outreach.contactedLeads() alone missed manual moves.)
        long contacted = leads.byStage().getOrDefault(LeadStage.CONTACTED, 0L)
                + leads.byStage().getOrDefault(LeadStage.QUALIFIED, 0L)
                + leads.byStage().getOrDefault(LeadStage.PROPOSAL_SENT, 0L)
                + won;
        FunnelView funnel = new FunnelView(leads.total(), analyzed,
                contacted, outreach.replied(), won);

        Map<String, Long> pipeline = new LinkedHashMap<>();
        for (LeadStage stage : LeadStage.values()) {
            pipeline.put(stage.name(), leads.byStage().getOrDefault(stage, 0L));
        }

        return new DashboardView(funnel, pipeline,
                new ProposalSummary(proposalStats.total(), proposalStats.sent(), proposalStats.accepted()),
                credit.balance(organizationId));
    }

    @Override
    public TeamPerformanceView teamPerformance(UUID organizationId) {
        DashboardView dashboard = dashboard(organizationId);

        // Per-member outreach + credit usage, keyed by user id, then joined onto the member roster
        // (so a member with zero activity still appears at 0 — the point is to see WHO is active).
        Map<UUID, AcquisitionFacade.MemberOutreachStat> outreach = acquisition.memberOutreachStats(organizationId)
                .stream().collect(java.util.stream.Collectors.toMap(
                        AcquisitionFacade.MemberOutreachStat::userId, s -> s, (a, b) -> a));
        Map<UUID, Long> creditsUsed = credit.creditsUsedByActor(organizationId);
        Map<UUID, Integer> caps = credit.memberCaps(organizationId);

        List<OrgMemberView> members = orgs.membersOf(organizationId);
        Map<UUID, String> emails = users.emailsByIds(members.stream().map(OrgMemberView::userId).toList());

        List<TeamPerformanceView.MemberPerformance> rows = new ArrayList<>();
        for (OrgMemberView member : members) {
            AcquisitionFacade.MemberOutreachStat s = outreach.get(member.userId());
            long sent = s == null ? 0 : s.sent();
            long replied = s == null ? 0 : s.replied();
            int rate = sent > 0 ? (int) Math.round((replied * 100.0) / sent) : 0;
            String email = emails.getOrDefault(member.userId(), "—");
            // Display name precedence: owner-assigned label → the user's own profile name → their email.
            String profileName = users.findContact(member.userId())
                    .map(UserDirectoryFacade.UserContact::name).filter(n -> n != null && !n.isBlank()).orElse(null);
            String displayName = member.displayName() != null ? member.displayName()
                    : profileName != null ? profileName : email;
            GmailStatus gmailStatus = gmail.status(member.userId()); // the member's sending mailbox
            rows.add(new TeamPerformanceView.MemberPerformance(
                    member.userId(),
                    displayName,
                    email,
                    member.role().name(),
                    gmailStatus.connected(),
                    gmailStatus.email(),
                    sent, replied, rate,
                    creditsUsed.getOrDefault(member.userId(), 0L),
                    caps.get(member.userId())));
        }
        // Most active first (by emails sent, then replies) so the busiest members surface at the top.
        rows.sort(Comparator
                .comparingLong(TeamPerformanceView.MemberPerformance::sent)
                .thenComparingLong(TeamPerformanceView.MemberPerformance::replied)
                .reversed());
        return new TeamPerformanceView(dashboard, rows);
    }
}
