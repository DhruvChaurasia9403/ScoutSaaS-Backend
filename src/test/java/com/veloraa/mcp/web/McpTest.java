package com.veloraa.mcp.web;

import com.veloraa.auth.api.PatFacade;
import com.veloraa.shared.id.UuidV7;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** MCP JSON-RPC endpoint: PAT auth, initialize, tools/list, tools/call, scope enforcement. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class McpTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private PatFacade pats;
    @Autowired
    private JdbcTemplate jdbc;

    private String writeToken;
    private String readToken;

    @BeforeEach
    void setup() {
        jdbc.execute("TRUNCATE TABLE users CASCADE");
        jdbc.execute("TRUNCATE TABLE leads CASCADE");
        UUID userId = UuidV7.generate();
        String suffix = UUID.randomUUID().toString().substring(0, 12);
        jdbc.update("INSERT INTO users (id, google_sub, email, name) VALUES (?, ?, ?, ?)",
                userId, "sub-" + suffix, suffix + "@test.dev", "Test User");
        UUID orgId = UuidV7.generate();
        jdbc.update("INSERT INTO organizations (id, name, slug, is_personal, owner_id) VALUES (?, ?, ?, ?, ?)",
                orgId, "Org " + suffix, "org-" + suffix, true, userId);
        jdbc.update("INSERT INTO organization_members (organization_id, user_id, org_role, created_at) "
                + "VALUES (?, ?, ?, now())", orgId, userId, "OWNER");
        writeToken = pats.create(userId, orgId, "write-token", "write").token();
        readToken = pats.create(userId, orgId, "read-token", "read").token();
    }

    private ResultActions rpc(String token, String body) throws Exception {
        var builder = post("/api/v1/mcp").contentType(MediaType.APPLICATION_JSON).content(body);
        if (token != null) {
            builder = builder.header("Authorization", "Bearer " + token);
        }
        return mockMvc.perform(builder);
    }

    @Test
    void initializeReturnsServerInfo() throws Exception {
        rpc(writeToken, "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"initialize\",\"params\":{}}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.serverInfo.name").value("veloraa-mcp"))
                .andExpect(jsonPath("$.result.protocolVersion").exists());
    }

    @Test
    void toolsListIncludesCoreTools() throws Exception {
        rpc(writeToken, "{\"jsonrpc\":\"2.0\",\"id\":2,\"method\":\"tools/list\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.tools[?(@.name=='list_leads')]").exists())
                .andExpect(jsonPath("$.result.tools[?(@.name=='generate_outreach')]").exists());
    }

    @Test
    void callListLeadsReturnsTextContent() throws Exception {
        rpc(writeToken, "{\"jsonrpc\":\"2.0\",\"id\":3,\"method\":\"tools/call\","
                + "\"params\":{\"name\":\"list_leads\",\"arguments\":{}}}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.isError").value(false))
                .andExpect(jsonPath("$.result.content[0].type").value("text"))
                .andExpect(jsonPath("$.result.content[0].text").exists());
    }

    @Test
    void missingTokenIsUnauthorized() throws Exception {
        rpc(null, "{\"jsonrpc\":\"2.0\",\"id\":4,\"method\":\"initialize\",\"params\":{}}")
                .andExpect(status().isUnauthorized());
    }

    @Test
    void readScopeCannotCallWriteTool() throws Exception {
        rpc(readToken, "{\"jsonrpc\":\"2.0\",\"id\":5,\"method\":\"tools/call\","
                + "\"params\":{\"name\":\"discover_leads\",\"arguments\":{\"city\":\"Pune\"}}}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.isError").value(true))
                .andExpect(jsonPath("$.result.content[0].text").value(org.hamcrest.Matchers.containsString("write")));
    }

    @Test
    void unknownToolReturnsRpcError() throws Exception {
        rpc(writeToken, "{\"jsonrpc\":\"2.0\",\"id\":6,\"method\":\"tools/call\","
                + "\"params\":{\"name\":\"does_not_exist\",\"arguments\":{}}}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.error.code").value(-32602));
    }
}
