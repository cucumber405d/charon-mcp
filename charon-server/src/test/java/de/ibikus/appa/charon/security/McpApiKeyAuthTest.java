package de.ibikus.appa.charon.security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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
@SpringBootTest(properties = { "mcp.auth.mode=api-key", "mcp.auth.apiKey=test-key" })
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
		registry.add("mcp.sandbox.prompts.dir", () -> promptsDir.toString());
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
}
