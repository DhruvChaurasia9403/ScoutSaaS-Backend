package com.veloraa.intelligence.internal;

import com.veloraa.shared.domain.AbstractCreatedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.util.List;
import java.util.UUID;

/** A stored AI analysis of a lead (append-only; latest per org_lead is current). */
@Entity
@Table(name = "lead_analyses")
public class LeadAnalysis extends AbstractCreatedEntity {

    @Column(name = "organization_id", nullable = false, updatable = false)
    private UUID organizationId;

    @Column(name = "org_lead_id", nullable = false, updatable = false)
    private UUID orgLeadId;

    @Column(name = "lead_id", nullable = false, updatable = false)
    private UUID leadId;

    @Column(name = "health_score", nullable = false)
    private int healthScore;

    @Column(name = "website_score", nullable = false)
    private int websiteScore;

    @Column(name = "seo_score", nullable = false)
    private int seoScore;

    @Column(name = "mobile_score", nullable = false)
    private int mobileScore;

    @Column(name = "social_score", nullable = false)
    private int socialScore;

    @Column(name = "opportunity_score", nullable = false)
    private int opportunityScore;

    @Column(name = "summary")
    private String summary;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "gaps", nullable = false, columnDefinition = "jsonb")
    private List<AnalysisJson.GapJson> gaps = List.of();

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "recommendations", nullable = false, columnDefinition = "jsonb")
    private List<AnalysisJson.RecommendationJson> recommendations = List.of();

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "signals", nullable = false, columnDefinition = "jsonb")
    private SiteSignals signals;

    @Column(name = "model")
    private String model;

    @Column(name = "schema_version", nullable = false)
    private String schemaVersion = "v1";

    protected LeadAnalysis() {
    }

    LeadAnalysis(UUID organizationId, UUID orgLeadId, UUID leadId,
                 AnalysisJson ai, SiteSignals signals, String model) {
        this.organizationId = organizationId;
        this.orgLeadId = orgLeadId;
        this.leadId = leadId;
        this.healthScore = clamp(ai.healthScore());
        this.websiteScore = clamp(ai.websiteScore());
        this.seoScore = clamp(ai.seoScore());
        this.mobileScore = clamp(ai.mobileScore());
        this.socialScore = clamp(ai.socialScore());
        this.opportunityScore = clamp(ai.opportunityScore());
        this.summary = ai.summary();
        this.gaps = ai.gaps() != null ? ai.gaps() : List.of();
        this.recommendations = ai.recommendations() != null ? ai.recommendations() : List.of();
        this.signals = signals;
        this.model = model;
        this.schemaVersion = "v1";
    }

    private static int clamp(int value) {
        return Math.max(0, Math.min(100, value));
    }

    public UUID getOrgLeadId() {
        return orgLeadId;
    }

    public int getHealthScore() {
        return healthScore;
    }

    public int getWebsiteScore() {
        return websiteScore;
    }

    public int getSeoScore() {
        return seoScore;
    }

    public int getMobileScore() {
        return mobileScore;
    }

    public int getSocialScore() {
        return socialScore;
    }

    public int getOpportunityScore() {
        return opportunityScore;
    }

    public String getSummary() {
        return summary;
    }

    public List<AnalysisJson.GapJson> getGaps() {
        return gaps;
    }

    public List<AnalysisJson.RecommendationJson> getRecommendations() {
        return recommendations;
    }

    public String getModel() {
        return model;
    }
}
