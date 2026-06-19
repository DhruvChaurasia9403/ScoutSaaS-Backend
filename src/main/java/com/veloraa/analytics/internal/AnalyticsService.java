package com.veloraa.analytics.internal;

import com.veloraa.acquisition.api.AcquisitionFacade;
import com.veloraa.acquisition.api.OutreachStats;
import com.veloraa.analytics.api.AnalyticsFacade;
import com.veloraa.analytics.api.DashboardView;
import com.veloraa.analytics.api.FunnelView;
import com.veloraa.analytics.api.ProposalSummary;
import com.veloraa.credit.api.CreditFacade;
import com.veloraa.discovery.api.DiscoveryFacade;
import com.veloraa.discovery.api.LeadStage;
import com.veloraa.discovery.api.LeadStats;
import com.veloraa.intelligence.api.IntelligenceFacade;
import com.veloraa.proposal.api.ProposalFacade;
import com.veloraa.proposal.api.ProposalStats;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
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

    AnalyticsService(DiscoveryFacade discovery, IntelligenceFacade intelligence, AcquisitionFacade acquisition,
                     ProposalFacade proposals, CreditFacade credit) {
        this.discovery = discovery;
        this.intelligence = intelligence;
        this.acquisition = acquisition;
        this.proposals = proposals;
        this.credit = credit;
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
}
