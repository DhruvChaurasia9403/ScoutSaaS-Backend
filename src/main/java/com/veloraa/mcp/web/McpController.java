package com.veloraa.mcp.web;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.veloraa.auth.api.PatFacade;
import com.veloraa.auth.api.PatPrincipal;
import com.veloraa.mcp.internal.McpTool;
import com.veloraa.mcp.internal.McpToolRegistry;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Model Context Protocol server (JSON-RPC 2.0 over HTTP). Authenticated by a PAT in
 * the Authorization header; every tool runs in that token's organization. Exposes
 * {@code initialize}, {@code tools/list}, and {@code tools/call}. Non-streaming
 * (single JSON response per request) — the simple Streamable-HTTP shape.
 */
@RestController
@RequestMapping("/api/v1/mcp")
class McpController {

    private static final String PROTOCOL_VERSION = "2024-11-05";

    private final PatFacade pats;
    private final McpToolRegistry registry;
    private final ObjectMapper mapper;

    McpController(PatFacade pats, McpToolRegistry registry, ObjectMapper mapper) {
        this.pats = pats;
        this.registry = registry;
        this.mapper = mapper;
    }

    @PostMapping
    ResponseEntity<JsonNode> rpc(@RequestHeader(name = "Authorization", required = false) String authorization,
                                 @RequestBody JsonNode request) {
        PatPrincipal principal = pats.authenticate(bearer(authorization)).orElse(null);
        if (principal == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(error(request.get("id"), -32001, "Invalid or missing access token."));
        }

        String method = request.path("method").asText("");
        // JSON-RPC notifications carry no id and expect no response body.
        if (method.startsWith("notifications/") || request.get("id") == null) {
            return ResponseEntity.accepted().build();
        }
        JsonNode id = request.get("id");

        return switch (method) {
            case "initialize" -> ok(result(id, initializeResult(request.path("params"))));
            case "ping" -> ok(result(id, mapper.createObjectNode()));
            case "tools/list" -> ok(result(id, toolsList()));
            case "tools/call" -> ok(toolsCall(id, principal, request.path("params")));
            default -> ok(error(id, -32601, "Method not found: " + method));
        };
    }

    private ObjectNode initializeResult(JsonNode params) {
        ObjectNode result = mapper.createObjectNode();
        String requested = params.path("protocolVersion").asText(PROTOCOL_VERSION);
        result.put("protocolVersion", requested.isBlank() ? PROTOCOL_VERSION : requested);
        result.set("capabilities", mapper.createObjectNode().set("tools", mapper.createObjectNode()));
        ObjectNode serverInfo = mapper.createObjectNode();
        serverInfo.put("name", "veloraa-mcp");
        serverInfo.put("version", "1.0.0");
        result.set("serverInfo", serverInfo);
        return result;
    }

    private ObjectNode toolsList() {
        ObjectNode result = mapper.createObjectNode();
        ArrayNode toolsArray = result.putArray("tools");
        for (McpTool tool : registry.tools()) {
            ObjectNode node = mapper.createObjectNode();
            node.put("name", tool.name());
            node.put("description", tool.description());
            node.set("inputSchema", mapper.valueToTree(tool.inputSchema()));
            toolsArray.add(node);
        }
        return result;
    }

    private JsonNode toolsCall(JsonNode id, PatPrincipal principal, JsonNode params) {
        String name = params.path("name").asText("");
        McpTool tool = registry.find(name).orElse(null);
        if (tool == null) {
            return error(id, -32602, "Unknown tool: " + name);
        }
        if (!principal.hasScope(tool.requiredScope())) {
            return result(id, toolContent("This token lacks the '" + tool.requiredScope() + "' scope.", true));
        }
        try {
            JsonNode arguments = params.has("arguments") ? params.get("arguments") : mapper.createObjectNode();
            String text = tool.handler().execute(principal, arguments);
            return result(id, toolContent(text, false));
        } catch (RuntimeException e) {
            String message = e.getMessage() != null ? e.getMessage() : "Tool execution failed.";
            return result(id, toolContent(message, true));
        }
    }

    private ObjectNode toolContent(String text, boolean isError) {
        ObjectNode result = mapper.createObjectNode();
        ArrayNode content = result.putArray("content");
        ObjectNode item = mapper.createObjectNode();
        item.put("type", "text");
        item.put("text", text);
        content.add(item);
        result.put("isError", isError);
        return result;
    }

    private ObjectNode result(JsonNode id, JsonNode resultNode) {
        ObjectNode response = mapper.createObjectNode();
        response.put("jsonrpc", "2.0");
        setId(response, id);
        response.set("result", resultNode);
        return response;
    }

    private ObjectNode error(JsonNode id, int code, String message) {
        ObjectNode response = mapper.createObjectNode();
        response.put("jsonrpc", "2.0");
        setId(response, id);
        ObjectNode err = mapper.createObjectNode();
        err.put("code", code);
        err.put("message", message);
        response.set("error", err);
        return response;
    }

    private static void setId(ObjectNode response, JsonNode id) {
        if (id == null || id.isNull()) {
            response.putNull("id");
        } else {
            response.set("id", id);
        }
    }

    private static ResponseEntity<JsonNode> ok(JsonNode body) {
        return ResponseEntity.ok(body);
    }

    private static String bearer(String authorization) {
        if (authorization == null) {
            return null;
        }
        String prefix = "Bearer ";
        return authorization.startsWith(prefix) ? authorization.substring(prefix.length()).trim() : authorization.trim();
    }
}
