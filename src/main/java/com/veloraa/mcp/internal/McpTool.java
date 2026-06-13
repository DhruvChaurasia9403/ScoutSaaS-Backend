package com.veloraa.mcp.internal;

import com.fasterxml.jackson.databind.JsonNode;
import com.veloraa.auth.api.PatPrincipal;

import java.util.Map;

/** A single MCP tool: its advertised schema plus the handler that runs it in a PAT's org context. */
public record McpTool(String name, String description, String requiredScope,
                      Map<String, Object> inputSchema, Handler handler) {

    @FunctionalInterface
    public interface Handler {
        /** Execute the tool; the returned text becomes the tool-call result content. */
        String execute(PatPrincipal principal, JsonNode arguments);
    }
}
