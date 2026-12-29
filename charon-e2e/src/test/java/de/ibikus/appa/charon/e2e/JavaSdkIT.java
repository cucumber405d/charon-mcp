package de.ibikus.appa.charon.e2e;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.spec.McpError;
import io.modelcontextprotocol.spec.McpSchema;

/** Is the hand-written protocol compatible with the official Java SDK? */
class JavaSdkIT {

	private static final String PROMPT = """
			name: %s
			description: Shows a file
			inputSchema:
			  type: object
			  properties: {path: {type: string}}
			  required: [path]
			messagesTemplate:
			  - role: user
			    content: "Content: {{fileContent}}"
			""";

	@TempDir
	private static Path directory;
	private static CharonProcess server;

	@BeforeAll
	static void start() throws Exception {
		Files.createDirectories(directory.resolve("docs/prompts"));
		Files.writeString(directory.resolve("docs/prompts/show.yaml"), PROMPT.formatted("show"));
		server = CharonProcess.start(directory, "--mcp.prompts.reload=true",
				"--mcp.prompts.reload-interval-seconds=1");
		Files.writeString(directory.resolve("data/sandbox/hello.txt"), "hello e2e");
	}

	@AfterAll
	static void stop() throws Exception {
		server.close();
	}

	@Test
	void toolsAreListedCalledAndTheirFailuresReported() {
		try (McpSyncClient client = McpClients.sdk(server, null).build()) {
			McpSchema.InitializeResult info = client.initialize();
			assertThat(info.protocolVersion()).isEqualTo("2025-11-25");
			assertThat(info.serverInfo().name()).isEqualTo("charon");

			assertThat(client.listTools().tools()).extracting(McpSchema.Tool::name).contains("ping", "fs.read",
					"fs.delete");

			McpSchema.CallToolResult read = McpClients.call(client, "fs.read", Map.of("path", "sandbox/hello.txt"));
			assertThat(read.isError()).isFalse();
			assertThat(McpClients.text(read)).contains("hello e2e");

			McpSchema.CallToolResult outside = McpClients.call(client, "fs.read", Map.of("path", "sandbox/../../x.txt"));
			assertThat(outside.isError()).isTrue();
			assertThat(McpClients.text(outside)).doesNotContain(directory.toString());

			assertThatThrownBy(() -> McpClients.call(client, "no.such.tool", Map.of())).isInstanceOf(McpError.class);
		}
	}

	@Test
	void aFileIsDeletedOnlyAfterTheUserHasAgreed() throws Exception {
		Path file = Files.writeString(directory.resolve("data/sandbox/old.txt"), "old");
		Map<String, Object> arguments = Map.of("path", "sandbox/old.txt");
		try (McpSyncClient client = McpClients.sdk(server, null).build()) {
			client.initialize();
			assertThat(McpClients.text(McpClients.call(client, "fs.delete", arguments))).contains("elicitation");
		}
		assertThat(file).exists();
		try (McpSyncClient client = McpClients.approving(server).build()) {
			client.initialize();
			assertThat(McpClients.call(client, "fs.delete", arguments).isError()).isFalse();
		}
		assertThat(file).doesNotExist();
		assertThat(server.output()).contains("approval tool=fs.delete caller=- answer=impossible",
				"approval tool=fs.delete caller=- answer=accept");
	}

	@Test
	void resourcesPromptsAndCompletion() {
		try (McpSyncClient client = McpClients.sdk(server, null).build()) {
			client.initialize();

			McpSchema.Resource hello = client.listResources().resources().stream()
					.filter(resource -> resource.uri().endsWith("hello.txt")).findFirst().orElseThrow();
			assertThat(client.readResource(hello).contents().getFirst())
					.isInstanceOfSatisfying(McpSchema.TextResourceContents.class,
							text -> assertThat(text.text()).isEqualTo("hello e2e"));

			var prompt = client.getPrompt(new McpSchema.GetPromptRequest("show", Map.of("path", "sandbox/hello.txt")));
			assertThat(((McpSchema.TextContent) prompt.messages().getFirst().content()).text())
					.isEqualTo("Content: hello e2e");

			var completion = client.completeCompletion(new McpSchema.CompleteRequest(
					new McpSchema.PromptReference("show"), new McpSchema.CompleteRequest.CompleteArgument("path", "sandbox/he")));
			assertThat(completion.completion().values()).containsExactly("sandbox/hello.txt");
		}
	}

	@Test
	void aSubscribedFileIsReportedWhenItChanges() throws Exception {
		CountDownLatch updated = new CountDownLatch(1);
		Path file = Files.writeString(directory.resolve("data/sandbox/watched.txt"), "old");
		try (McpSyncClient client = McpClients.sdk(server, null).resourcesUpdateConsumer(contents -> {
			if (contents.stream().anyMatch(content -> content instanceof McpSchema.TextResourceContents text
					&& text.text().equals("new"))) {
				updated.countDown();
			}
		}).build()) {
			client.initialize();
			client.subscribeResource(new McpSchema.SubscribeRequest("charon-fs://sandbox/watched.txt"));
			Files.writeString(file, "new");

			assertThat(updated.await(20, TimeUnit.SECONDS)).isTrue();
		}
	}

	@Test
	void theClientIsToldAboutNewPrompts() throws Exception {
		CountDownLatch changed = new CountDownLatch(1);
		try (McpSyncClient client = McpClients.sdk(server, null).promptsChangeConsumer(prompts -> {
			if (prompts.stream().anyMatch(prompt -> prompt.name().equals("added"))) {
				changed.countDown();
			}
		}).build()) {
			client.initialize();
			Files.writeString(directory.resolve("docs/prompts/added.yaml"), PROMPT.formatted("added"));

			assertThat(changed.await(20, TimeUnit.SECONDS)).isTrue();
		}
	}

	@Test
	void theActuatorIsNotOnThePublicPort() throws Exception {
		for (String endpoint : new String[] { "", "/health", "/prometheus", "/loggers", "/mappings" }) {
			assertThat(server.get(server.url + "/actuator" + endpoint).statusCode()).as(endpoint).isEqualTo(404);
		}
		assertThat(server.get(server.url + "/livez").body()).isEqualTo("{\"status\":\"UP\"}");

		assertThat(server.get(server.managementUrl + "/actuator/health").statusCode()).isEqualTo(200);
		assertThat(server.get(server.managementUrl + "/actuator/loggers").statusCode()).isEqualTo(404);
	}

	@Test
	void everyLogRecordIsWrittenOnceAsJson() throws Exception {
		assertThat(server.output().lines().filter(line -> line.contains("Started CharonApplication"))).singleElement()
				.asString().startsWith("{").endsWith("}");
	}

	@Test
	void everyCallIsAuditedAndMeasuredWithoutItsArguments() throws Exception {
		try (McpSyncClient client = McpClients.sdk(server, null).build()) {
			client.initialize();
			McpClients.call(client, "fs.create", Map.of("path", "sandbox/audit.txt", "content", "private-content"));
		}

		assertThat(server.output()).contains("tool=fs.create risk=WRITE caller=- outcome=ok")
				.doesNotContain("private-content");
		assertThat(server.get(server.managementUrl + "/actuator/prometheus").body())
				.containsPattern("mcp_tool_call_seconds_count\\{[^}]*outcome=\"ok\"[^}]*tool=\"fs.create\"");
	}
}
