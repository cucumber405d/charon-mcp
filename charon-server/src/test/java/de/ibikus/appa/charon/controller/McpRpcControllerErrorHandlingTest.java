package de.ibikus.appa.charon.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import de.ibikus.appa.charon.testsupport.McpSessions;
import de.ibikus.appa.charon.testsupport.Symlinks;

/**
 * Protocol-level behaviour of tools/call and JSON-RPC errors (stage 0 of the improvement plan):
 * tool failures are results with isError=true, never leak server paths, arguments are validated
 * against the tool's JSON Schema, and file contents never reach the log.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ExtendWith(OutputCaptureExtension.class)
class McpRpcControllerErrorHandlingTest {

	private static Path sandbox;
	private static Path outside;
	private static Path prompts;

	@Autowired
	private MockMvc mvc;

	private String session() throws Exception {
		return McpSessions.open(mvc);
	}

	@BeforeAll
	static void createDirectories() throws IOException {
		sandbox = Files.createTempDirectory("mcp-sandbox-rpc-");
		outside = Files.createTempDirectory("mcp-outside-rpc-");
		prompts = Files.createTempDirectory("mcp-prompts-rpc-");
	}

	@DynamicPropertySource
	static void props(DynamicPropertyRegistry registry) {
		registry.add("charon.capabilities.fs.roots.sandbox.path", () -> sandbox.toString());
		registry.add("mcp.prompts.dir", () -> prompts.toString());
	}

	@BeforeEach
	void cleanSandbox() throws IOException {
		try (var files = Files.list(sandbox)) {
			for (Path p : files.toList()) {
				Files.delete(p);
			}
		}
	}

	private ResultActions rpc(String body) throws Exception {
		return mvc.perform(post("/mcp").header("Mcp-Session-Id", session()).contentType(MediaType.APPLICATION_JSON)
				.accept(MediaType.APPLICATION_JSON, MediaType.TEXT_EVENT_STREAM).content(body));
	}

	private ResultActions callTool(String name, String arguments) throws Exception {
		return rpc("{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/call\",\"params\":{\"name\":\"" + name
				+ "\",\"arguments\":" + arguments + "}}");
	}

	@Test
	void readingThroughSymlinkToOutsideIsAToolError() throws Exception {
		Files.writeString(outside.resolve("secret.txt"), "TOP SECRET");
		Symlinks.createOrSkip(sandbox.resolve("link"), outside);

		callTool("fs.read", "{\"path\":\"sandbox/link/secret.txt\"}")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.isError").value(true))
				.andExpect(jsonPath("$.result.content[0].text", Matchers.not(Matchers.containsString("TOP SECRET"))));
	}

	@Test
	void missingFileIsAToolErrorWithoutServerPath() throws Exception {
		String text = callTool("fs.read", "{\"path\":\"sandbox/nope.txt\"}")
				.andExpect(jsonPath("$.error").doesNotExist())
				.andExpect(jsonPath("$.result.isError").value(true))
				.andReturn().getResponse().getContentAsString();

		assertThat(text).contains("nope.txt").doesNotContain(sandbox.toString()).doesNotContain(sandbox.toRealPath().toString());
	}

	@Test
	void forbiddenExtensionIsAToolError() throws Exception {
		callTool("fs.create", "{\"path\":\"sandbox/x.exe\",\"content\":\"MZ\"}")
				.andExpect(jsonPath("$.result.isError").value(true));
		assertThat(sandbox.resolve("x.exe")).doesNotExist();
	}

	@Test
	void argumentsAreValidatedAgainstTheToolSchema() throws Exception {
		callTool("fs.read", "{\"path\":123,\"bogus\":true}")
				.andExpect(jsonPath("$.result.isError").value(true))
				.andExpect(jsonPath("$.result.content[0].text", Matchers.containsString("Invalid arguments")));
	}

	@Test
	void missingRequiredArgumentIsAToolError() throws Exception {
		callTool("fs.read", "{}")
				.andExpect(jsonPath("$.result.isError").value(true))
				.andExpect(jsonPath("$.result.content[0].text", Matchers.containsString("path")));
	}

	@Test
	void successfulReadIsNotAnError() throws Exception {
		Files.writeString(sandbox.resolve("hello.txt"), "hi");
		callTool("fs.read", "{\"path\":\"sandbox/hello.txt\"}")
				.andExpect(jsonPath("$.result.isError").value(false))
				.andExpect(jsonPath("$.result.content[0].text").value("hi"));
	}

	@Test
	void unknownToolIsAnInvalidParamsProtocolError() throws Exception {
		callTool("fs.does_not_exist", "{}")
				.andExpect(jsonPath("$.error.code").value(-32602));
	}

	@Test
	void malformedJsonIsAParseError() throws Exception {
		rpc("{bad json")
				.andExpect(jsonPath("$.jsonrpc").value("2.0"))
				.andExpect(jsonPath("$.id").value(Matchers.nullValue()))
				.andExpect(jsonPath("$.error.code").value(-32700));
	}

	@Test
	void requestWithoutMethodIsAnInvalidRequest() throws Exception {
		rpc("{\"jsonrpc\":\"2.0\",\"id\":5}")
				.andExpect(jsonPath("$.error.code").value(-32600));
	}

	@Test
	void fileContentNeverReachesTheLog(CapturedOutput output) throws Exception {
		Files.writeString(sandbox.resolve("private.txt"), "PRIVATE-CONTENT-4711");
		callTool("fs.read", "{\"path\":\"sandbox/private.txt\"}")
				.andExpect(jsonPath("$.result.content[0].text").value("PRIVATE-CONTENT-4711"));

		assertThat(output.getAll()).doesNotContain("PRIVATE-CONTENT-4711");
	}
}
