package com.veloraa.mcp.internal;

import com.fasterxml.jackson.databind.JsonNode;
import com.veloraa.acquisition.api.AcquisitionFacade;
import com.veloraa.acquisition.api.OutreachChannel;
import com.veloraa.acquisition.api.OutreachView;
import com.veloraa.analytics.api.AnalyticsFacade;
import com.veloraa.analytics.api.DashboardView;
import com.veloraa.analytics.api.FunnelView;
import com.veloraa.auth.api.PatPrincipal;
import com.veloraa.discovery.api.DiscoveryFacade;
import com.veloraa.discovery.api.DiscoveryRequest;
import com.veloraa.discovery.api.DiscoverySummary;
import com.veloraa.discovery.api.LeadStage;
import com.veloraa.discovery.api.LeadView;
import com.veloraa.discovery.api.Niche;
import com.veloraa.intelligence.api.AnalysisView;
import com.veloraa.intelligence.api.IntelligenceFacade;
import com.veloraa.shared.error.AppException;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * The tools exposed over MCP, each mapped to an existing module facade and run in
 * the PAT's organization. Read tools need the "read" scope; tools that spend
 * credits or mutate need "write".
 */
@Component
public class McpToolRegistry {

    private static final int MAX_LEADS_IN_OUTPUT = 25;

    private final DiscoveryFacade discovery;
    private final IntelligenceFacade intelligence;
    private final AcquisitionFacade acquisition;
    private final AnalyticsFacade analytics;
    private final List<McpTool> tools;

    McpToolRegistry(DiscoveryFacade discovery, IntelligenceFacade intelligence,
                    AcquisitionFacade acquisition, AnalyticsFacade analytics) {
        this.discovery = discovery;
        this.intelligence = intelligence;
        this.acquisition = acquisition;
        this.analytics = analytics;
        this.tools = buildTools();
    }

    public List<McpTool> tools() {
        return tools;
    }

    public Optional<McpTool> find(String name) {
        return tools.stream().filter(tool -> tool.name().equals(name)).findFirst();
    }

    private List<McpTool> buildTools() {
        return List.of(
                new McpTool("list_leads",
                        "List the organization's leads, optionally filtered by pipeline stage "
                                + "(NEW, CONTACTED, QUALIFIED, PROPOSAL_SENT, WON, LOST).",
                        "read",
                        objectSchema(Map.of("stage", stringProp("Optional pipeline stage filter.")), List.of()),
                        this::listLeads),

                new McpTool("get_dashboard",
                        "Get the org's funnel metrics, proposal totals, and credit balance.",
                        "read",
                        objectSchema(Map.of(), List.of()),
                        this::getDashboard),

                new McpTool("discover_leads",
                        "Find local businesses in a city and add them to the workspace (uses OpenStreetMap).",
                        "write",
                        objectSchema(Map.of(
                                "city", stringProp("City to search, e.g. \"Pune\"."),
                                "niches", stringProp("Comma-separated niches, e.g. \"RESTAURANT,CAFE\". "
                                        + "Omit to search all niches.")), List.of("city")),
                        this::discoverLeads),

                new McpTool("analyze_lead",
                        "Run the AI digital-health audit on a lead (costs 1 credit). "
                                + "Use the orgLeadId from list_leads.",
                        "write",
                        objectSchema(Map.of("orgLeadId", stringProp("The lead's orgLeadId (UUID).")),
                                List.of("orgLeadId")),
                        this::analyzeLead),

                new McpTool("generate_outreach",
                        "Generate an outreach draft for a lead on a channel (EMAIL, LINKEDIN, WHATSAPP). "
                                + "Costs 1 credit; the lead must be analyzed first.",
                        "write",
                        objectSchema(Map.of(
                                "orgLeadId", stringProp("The lead's orgLeadId (UUID)."),
                                "channel", stringProp("EMAIL, LINKEDIN, or WHATSAPP.")),
                                List.of("orgLeadId", "channel")),
                        this::generateOutreach));
    }

    // ---- handlers --------------------------------------------------------

    private String listLeads(PatPrincipal principal, JsonNode args) {
        String stageArg = optText(args, "stage");
        LeadStage filter = stageArg == null ? null : LeadStage.valueOf(stageArg.trim().toUpperCase());
        List<LeadView> leads = discovery.listLeads(principal.organizationId(), filter);
        if (leads.isEmpty()) {
            return "No leads found" + (filter != null ? " in stage " + filter : "") + ".";
        }
        String lines = leads.stream().limit(MAX_LEADS_IN_OUTPUT)
                .map(l -> "- " + safe(l.name()) + " [" + l.stage() + "] orgLeadId=" + l.orgLeadId()
                        + (l.city() != null ? " (" + l.city() + ")" : ""))
                .collect(Collectors.joining("\n"));
        String more = leads.size() > MAX_LEADS_IN_OUTPUT
                ? "\n…and " + (leads.size() - MAX_LEADS_IN_OUTPUT) + " more." : "";
        return leads.size() + " lead(s):\n" + lines + more;
    }

    private String getDashboard(PatPrincipal principal, JsonNode args) {
        DashboardView d = analytics.dashboard(principal.organizationId());
        FunnelView f = d.funnel();
        return ("Funnel — discovered %d, analyzed %d, contacted %d, replied %d, won %d.%n"
                + "Proposals — %d total, %d sent, %d accepted.%n"
                + "Credit balance: %d.")
                .formatted(f.discovered(), f.analyzed(), f.contacted(), f.replied(), f.won(),
                        d.proposals().total(), d.proposals().sent(), d.proposals().accepted(), d.creditBalance());
    }

    private String discoverLeads(PatPrincipal principal, JsonNode args) {
        String city = requireText(args, "city");
        String nichesArg = optText(args, "niches");
        List<String> niches = (nichesArg == null || nichesArg.isBlank())
                ? Niche.catalog().stream().map(Niche::key).toList()
                : List.of(nichesArg.split("\\s*,\\s*"));
        DiscoverySummary s = discovery.discover(principal.organizationId(),
                new DiscoveryRequest(null, null, city, niches));
        return "Discovered in %s: %d found, %d new to the platform, %d added to your workspace."
                .formatted(city, s.found(), s.newGlobalLeads(), s.addedToOrg());
    }

    private String analyzeLead(PatPrincipal principal, JsonNode args) {
        UUID orgLeadId = requireUuid(args, "orgLeadId");
        AnalysisView a = intelligence.analyze(principal.organizationId(), orgLeadId, principal.userId());
        String gaps = a.gaps() == null ? "" : a.gaps().stream().limit(5)
                .map(g -> "- " + g.text()).collect(Collectors.joining("\n"));
        return ("Digital health %d/100 (opportunity %d).%n%s%s")
                .formatted(a.healthScore(), a.opportunityScore(),
                        a.summary() == null ? "" : a.summary(),
                        gaps.isBlank() ? "" : "%nGaps:%n".formatted() + gaps);
    }

    private String generateOutreach(PatPrincipal principal, JsonNode args) {
        UUID orgLeadId = requireUuid(args, "orgLeadId");
        OutreachChannel channel = parseChannel(requireText(args, "channel"));
        OutreachView o = acquisition.generate(principal.organizationId(), orgLeadId, channel, principal.userId());
        String subject = o.subject() != null && !o.subject().isBlank() ? "Subject: " + o.subject() + "\n\n" : "";
        return subject + o.body();
    }

    // ---- helpers ---------------------------------------------------------

    private static OutreachChannel parseChannel(String value) {
        try {
            return OutreachChannel.valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw AppException.validation("channel must be EMAIL, LINKEDIN, or WHATSAPP.");
        }
    }

    private static String optText(JsonNode args, String key) {
        JsonNode node = args == null ? null : args.get(key);
        if (node == null || node.isNull() || node.asText().isBlank()) {
            return null;
        }
        return node.asText();
    }

    private static String requireText(JsonNode args, String key) {
        String value = optText(args, key);
        if (value == null) {
            throw AppException.validation("Missing required argument: " + key);
        }
        return value;
    }

    private static UUID requireUuid(JsonNode args, String key) {
        try {
            return UUID.fromString(requireText(args, key));
        } catch (IllegalArgumentException e) {
            throw AppException.validation("Argument " + key + " must be a valid UUID.");
        }
    }

    private static String safe(String name) {
        return name == null || name.isBlank() ? "(unnamed)" : name;
    }

    private static Map<String, Object> objectSchema(Map<String, Object> properties, List<String> required) {
        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "object");
        schema.put("properties", properties);
        schema.put("required", required);
        return schema;
    }

    private static Map<String, Object> stringProp(String description) {
        return Map.of("type", "string", "description", description);
    }
}
