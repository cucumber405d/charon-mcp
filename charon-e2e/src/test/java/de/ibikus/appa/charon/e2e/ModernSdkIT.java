package de.ibikus.appa.charon.e2e;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.modelcontextprotocol.modern.McpSchema;
import io.modelcontextprotocol.modern.client.McpClient;
import io.modelcontextprotocol.modern.client.McpSyncClient;
import io.modelcontextprotocol.modern.client.SubscriptionEvent;
import io.modelcontextprotocol.modern.client.transport.HttpClientMcpTransport;

/** The client of the official Java SDK for revision 2026-07-28, which needs no session. */
class ModernSdkIT {

	@TempDir
	private static Path directory;
	private static CharonProcess server;
	private static McpSyncClient client;

	@BeforeAll
	static void start() throws Exception {
		Files.createDirectories(directory.resolve("docs/prompts"));
		Files.writeString(directory.resolve("docs/prompts/show.yaml"), """
				name: show
				inputSchema:
				  type: object
				  properties: {path: {type: string}}
				  required: [path]
				messagesTemplate:
				  - role: user
				    content: "Content: {{fileContent}}"
				""");
		server = CharonProcess.start(directory);
		Files.writeString(directory.resolve("data/sandbox/two words.txt"), "hello modern");
		client = McpClient.sync(HttpClientMcpTransport.builder(server.url + "/mcp").build())
				.roundTimeout(Duration.ofSeconds(10)).build();
	}

	@AfterAll
	static void stop() throws Exception {
		server.close();
	}

	private static String text(McpSchema.Content content) {
		return ((McpSchema.TextContent) content).text();
	}

	@Test
	void theServerIsDiscoveredAndItsToolsAreCalled() {
		McpSchema.DiscoverResult info = client.discover();
		assertThat(info.supportedVersions()).startsWith("2026-07-28");
		assertThat(client.listTools().list().tools()).extracting(McpSchema.Tool::name).contains("ping", "fs.read");

		McpSchema.CallToolResult read = client.tool("fs.read").arguments(Map.of("path", "sandbox/two words.txt")).call();
		assertThat(read.isError()).isFalse();
		assertThat(text(read.content().getFirst())).contains("hello modern");

		McpSchema.CallToolResult outside = client.tool("fs.read").arguments(Map.of("path", "sandbox/../../x")).call();
		assertThat(outside.isError()).isTrue();
	}

	@Test
	void aFileIsDeletedOnlyAfterTheUserHasAgreed() throws Exception {
		Path file = Files.writeString(directory.resolve("data/sandbox/old.txt"), "old");
		List<String> questions = new ArrayList<>();
		var delete = client.tool("fs.delete").arguments(Map.of("path", "sandbox/old.txt"));

		assertThat(delete.formElicitation(request -> {
			questions.add(request.message());
			return McpSchema.ElicitResult.decline();
		}).call().isError()).isTrue();
		assertThat(questions).singleElement().asString().contains("fs.delete", "sandbox/old.txt");
		assertThat(file).exists();

		assertThat(delete.formElicitation(_ -> McpSchema.ElicitResult.accept(Map.of())).call().isError()).isFalse();
		assertThat(file).doesNotExist();
	}

	@Test
	void resourcesAndPrompts() {
		String uri = client.resources().list().resources().stream().map(McpSchema.Resource::uri)
				.filter(candidate -> candidate.contains("two%20words")).findFirst().orElseThrow();
		assertThat(client.resource(uri).read().contents().getFirst())
				.isInstanceOfSatisfying(McpSchema.TextResourceContents.class,
						contents -> assertThat(contents.text()).isEqualTo("hello modern"));

		McpSchema.GetPromptResult prompt = client.prompt("show")
				.arguments(Map.of("path", "sandbox/two words.txt")).get();
		assertThat(text(prompt.messages().getFirst().content())).contains("hello modern");
	}

	@Test
	void changesOfAResourceAreReported() throws Exception {
		Path file = Files.writeString(directory.resolve("data/sandbox/watched.txt"), "old");
		String uri = "charon-fs://sandbox/watched.txt";
		CountDownLatch subscribed = new CountDownLatch(1);
		CountDownLatch updated = new CountDownLatch(1);
		try (var listening = client.listen().resourceUpdates(uri).open(event -> {
			if (event instanceof SubscriptionEvent.Subscribed) {
				subscribed.countDown();
			} else if (event instanceof SubscriptionEvent.ResourceUpdated change && change.uri().equals(uri)) {
				updated.countDown();
			}
		})) {
			assertThat(subscribed.await(10, TimeUnit.SECONDS)).isTrue();
			Files.writeString(file, "new");
			assertThat(updated.await(20, TimeUnit.SECONDS)).isTrue();
		}
	}
}
