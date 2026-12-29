package de.ibikus.appa.charon.security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import de.ibikus.appa.charon.testsupport.McpSessions;

/**
 * Regression test: in api-key mode the /mcp endpoint must reject requests without a valid key.
 * A catch-all security chain once matched /mcp before the MCP chains and permitted everything.
 */
@SpringBootTest(properties = { "mcp.auth.mode=api-key", "mcp.auth.apiKey=test-key",
		"mcp.auth.apiKeys=second-key,third-key", "mcp.auth.api-key-scopes=files:read" })
@AutoConfigureMockMvc
class McpApiKeyAuthTest {

	private static final String TOOLS_LIST = "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/list\",\"params\":{}}";

	private static Path promptsDir;

	@Autowired
	private MockMvc mvc;

	@BeforeAll
	static void setup() throws IOException {
		promptsDir = Files.createTempDirectory("mcp-prompts-auth-test-");
	}

	@DynamicPropertySource
	static void props(DynamicPropertyRegistry registry) {
		registry.add("mcp.prompts.dir", () -> promptsDir.toString());
		registry.add("charon.capabilities.fs.roots.sandbox.path", () -> promptsDir.toString());
	}

	@Test
	void requestWithoutKeyIsRejected() throws Exception {
		mvc.perform(post("/mcp").contentType(MediaType.APPLICATION_JSON).content(TOOLS_LIST))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void requestWithWrongKeyIsRejected() throws Exception {
		mvc.perform(post("/mcp").contentType(MediaType.APPLICATION_JSON).content(TOOLS_LIST)
				.header("Authorization", "Bearer wrong-key"))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void requestWithValidKeyIsAccepted() throws Exception {
		mvc.perform(post("/mcp").contentType(MediaType.APPLICATION_JSON).content(McpSessions.INITIALIZE)
				.header("Authorization", "Bearer test-key"))
				.andExpect(status().isOk());
	}

	@Test
	void everyKeyOfTheListIsAccepted() throws Exception {
		mvc.perform(post("/mcp").contentType(MediaType.APPLICATION_JSON).content(McpSessions.INITIALIZE)
				.header("Authorization", "Bearer third-key"))
				.andExpect(status().isOk());
	}

	@Test
	void aKeyWithoutTheScopeIsRefusedWithAChallenge() throws Exception {
		McpAuthTestCalls calls = new McpAuthTestCalls(mvc, "test-key");

		calls.tool("fs.list", "{\"path\":\"sandbox\"}").andExpect(status().isOk())
				.andExpect(jsonPath("$.result.isError").value(false));
		calls.tool("fs.create", "{\"path\":\"sandbox/a.txt\",\"content\":\"x\"}").andExpect(status().isForbidden())
				.andExpect(header().string("WWW-Authenticate", "Bearer error=\"insufficient_scope\", scope=\"files:write\""))
				.andExpect(jsonPath("$.error.code").value(-32003));
	}

	@Test
	void thereIsNoAuthorizationServer() throws Exception {
		mvc.perform(get("/login")).andExpect(status().isNotFound());
		mvc.perform(get("/oauth2/authorize")).andExpect(status().isNotFound());
		mvc.perform(get("/.well-known/oauth-protected-resource")).andExpect(status().isNotFound());
	}
}
