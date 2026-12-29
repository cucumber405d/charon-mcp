package de.ibikus.appa.charon.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import de.ibikus.appa.charon.testsupport.McpSessions;
import de.ibikus.appa.charon.testsupport.McpSchema;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Contract test: every response of the server must be valid against the official MCP JSON Schema of the
 * revision it announces (2025-11-25). Envelopes are checked as {@code JSONRPCResultResponse} or
 * {@code JSONRPCErrorResponse}, results against the definition of their method.
 */
@SpringBootTest
@AutoConfigureMockMvc
class McpProtocolSchemaTest {

	private static final McpSchema SCHEMA = McpSchema.V2025_11_25;
	private static final JsonMapper MAPPER = JsonMapper.builder().build();

	private static Path sandbox;
	private static Path prompts;

	@Autowired
	private MockMvc mvc;

	private String session() throws Exception {
		return McpSessions.open(mvc);
	}

	@BeforeAll
	static void createDirectories() throws IOException {
		sandbox = Files.createTempDirectory("mcp-sandbox-schema-");
		Files.writeString(sandbox.resolve("hello.txt"), "hello");
		prompts = Path.of("../docs/prompts").toAbsolutePath().normalize();
		if (!Files.isDirectory(prompts)) {
			prompts = Path.of("docs/prompts").toAbsolutePath();
		}
	}

	@DynamicPropertySource
	static void props(DynamicPropertyRegistry registry) {
		registry.add("charon.capabilities.fs.roots.sandbox.path", () -> sandbox.toString());
		registry.add("mcp.prompts.dir", () -> prompts.toString());
	}

	private JsonNode rpc(String method, String params) throws Exception {
		String body = "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"" + method + "\",\"params\":" + params + "}";
		String response = mvc.perform(post("/mcp").header("Mcp-Session-Id", session()).contentType(MediaType.APPLICATION_JSON)
				.accept(MediaType.APPLICATION_JSON, MediaType.TEXT_EVENT_STREAM).content(body))
				.andReturn().getResponse().getContentAsString();
		return MAPPER.readTree(response);
	}

	private void assertResult(JsonNode response, String resultDefinition) {
		assertThat(SCHEMA.violations("JSONRPCResultResponse", response)).as("envelope of %s", response).isEmpty();
		assertThat(SCHEMA.violations(resultDefinition, response.get("result"))).as("%s in %s", resultDefinition, response)
				.isEmpty();
	}

	@Test
	void initialize() throws Exception {
		assertResult(rpc("initialize", "{\"protocolVersion\":\"2025-11-25\",\"capabilities\":{},"
				+ "\"clientInfo\":{\"name\":\"test\",\"version\":\"1\"}}"), "InitializeResult");
	}

	@Test
	void completion() throws Exception {
		JsonNode response = rpc("completion/complete", "{\"ref\":{\"type\":\"ref/resource\",\"uri\":\"charon-fs://{+path}\"},"
				+ "\"argument\":{\"name\":\"path\",\"value\":\"sandbox/HE\"}}");
		assertResult(response, "CompleteResult");
		assertThat(response.at("/result/completion/values/0").asString()).isEqualTo("sandbox/hello.txt");
	}

	@Test
	void setLevel() throws Exception {
		assertResult(rpc("logging/setLevel", "{\"level\":\"warning\"}"), "EmptyResult");
		assertThat(rpc("logging/setLevel", "{\"level\":\"loud\"}").at("/error/code").asInt()).isEqualTo(-32602);
	}

	@Test
	void ping() throws Exception {
		assertResult(rpc("ping", "{}"), "EmptyResult");
	}

	@Test
	void toolsList() throws Exception {
		assertResult(rpc("tools/list", "{}"), "ListToolsResult");
	}

	@Test
	void toolsCallSuccess() throws Exception {
		assertResult(rpc("tools/call", "{\"name\":\"fs.read\",\"arguments\":{\"path\":\"sandbox/hello.txt\"}}"),
				"CallToolResult");
	}

	@Test
	void toolsCallToolError() throws Exception {
		JsonNode response = rpc("tools/call", "{\"name\":\"fs.read\",\"arguments\":{\"path\":\"sandbox/missing.txt\"}}");
		assertResult(response, "CallToolResult");
		assertThat(response.at("/result/isError").asBoolean()).isTrue();
	}

	@Test
	void resourcesList() throws Exception {
		assertResult(rpc("resources/list", "{}"), "ListResourcesResult");
	}

	@Test
	void resourcesRead() throws Exception {
		assertResult(rpc("resources/read", "{\"uri\":\"charon-fs://sandbox/hello.txt\"}"), "ReadResourceResult");
	}

	@Test
	void resourceTemplatesList() throws Exception {
		assertResult(rpc("resources/templates/list", "{}"), "ListResourceTemplatesResult");
	}

	@Test
	void promptsList() throws Exception {
		assertResult(rpc("prompts/list", "{}"), "ListPromptsResult");
	}

	@Test
	void promptsGet() throws Exception {
		assertResult(rpc("prompts/get", "{\"name\":\"fs.first_lines\",\"arguments\":{\"path\":\"sandbox/hello.txt\",\"lines\":\"1\"}}"),
				"GetPromptResult");
	}

	@Test
	void toolsCallWithStructuredContent() throws Exception {
		JsonNode response = rpc("tools/call", "{\"name\":\"fs.list\",\"arguments\":{\"path\":\"sandbox\"}}");
		assertResult(response, "CallToolResult");
		assertThat(response.at("/result/structuredContent/files/0/name").asString()).isEqualTo("hello.txt");
	}

	@Test
	void resourceNotFound() throws Exception {
		JsonNode response = rpc("resources/read", "{\"uri\":\"charon-fs://sandbox/missing.txt\"}");
		assertThat(SCHEMA.violations("JSONRPCErrorResponse", response)).as("%s", response).isEmpty();
		assertThat(response.at("/error/code").asInt()).isEqualTo(-32002);
	}

	@Test
	void errorEnvelope() throws Exception {
		JsonNode response = rpc("does/not/exist", "{}");
		assertThat(SCHEMA.violations("JSONRPCErrorResponse", response)).as("%s", response).isEmpty();
	}
}
