package de.ibikus.appa.charon.e2e;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.postgresql.PostgreSQLContainer;

import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.spec.McpSchema;

/** A question about the demo database: prompt, query and masked result. The test takes the part of the model. */
class DatabaseIT {

	private static final Path DEMO = Path.of("../demo/workshop");

	@TempDir
	private static Path directory;
	private static PostgreSQLContainer container;
	private static String existingServer;
	private static String databaseName;
	private static CharonProcess server;

	@BeforeAll
	static void start() throws Exception {
		String url = createDatabase();
		try (Stream<Path> files = Files.list(DEMO.resolve("migrations"))) {
			for (Path file : files.sorted().toList()) {
				execute(url, Files.readString(file));
			}
		}
		server = CharonProcess.start(directory, "--charon.capabilities.db.enabled=true",
				"--charon.capabilities.db.url=" + url.replaceFirst("\\?.*", ""),
				"--charon.capabilities.db.password=charon-demo", "--charon.capabilities.db.schemas=workshop",
				"--charon.capabilities.db.write.enabled=true",
				"--charon.capabilities.db.write.username=charon_writer",
				"--charon.capabilities.db.write.password=charon-demo",
				"--charon.capabilities.db.catalog-directory=" + DEMO.resolve("catalog").toRealPath());
	}

	/** In a container, or in the server named by CHARON_TEST_POSTGRES; skipped without both, except in CI. */
	private static String createDatabase() throws SQLException {
		existingServer = System.getenv("CHARON_TEST_POSTGRES");
		if (existingServer != null) {
			databaseName = "charon_e2e_" + UUID.randomUUID().toString().replace("-", "");
			execute(existingServer, "create database " + databaseName);
			return existingServer.replaceFirst("/[^/?]*(\\?|$)", "/" + databaseName + "$1");
		}
		assumeTrue(System.getenv("CI") != null || DockerClientFactory.instance().isDockerAvailable(),
				"needs Docker or CHARON_TEST_POSTGRES");
		container = new PostgreSQLContainer("postgres:17-alpine");
		container.start();
		return "jdbc:postgresql://" + container.getHost() + ":" + container.getMappedPort(5432) + "/"
				+ container.getDatabaseName() + "?user=" + container.getUsername() + "&password=" + container.getPassword();
	}

	private static void execute(String url, String sql) throws SQLException {
		try (Connection connection = DriverManager.getConnection(url); Statement statement = connection.createStatement()) {
			statement.execute(sql);
		}
	}

	@AfterAll
	static void stop() throws Exception {
		if (server != null) {
			server.close();
		}
		if (container != null) {
			container.stop();
		}
		if (databaseName != null) {
			execute(existingServer, "drop database " + databaseName + " with (force)");
		}
	}

	@Test
	void fromAQuestionToAMaskedAnswer() throws Exception {
		String question = "Which customers in Berlin have open orders, and what are they worth?";
		try (McpSyncClient client = McpClients.sdk(server, null).build()) {
			client.initialize();

			var prompt = client.getPrompt(new McpSchema.GetPromptRequest("db.text_to_sql", Map.of("question", question)));
			String context = ((McpSchema.TextContent) prompt.messages().getFirst().content()).text();
			assertThat(context).contains(question, "workshop.order_total", "order_total.customer_id = customer.id",
					"PERSONAL DATA").doesNotContain("example.com", "Lindt");

			// What a model makes of it
			McpSchema.CallToolResult answer = McpClients.call(client, "db.query", Map.of("sql", """
					SELECT c.full_name, c.email, c.city, t.total
					FROM workshop.order_total t JOIN workshop.customer c ON t.customer_id = c.id
					WHERE c.city = ? AND t.status IN ('new', 'in_progress')""", "parameters", List.of("Berlin")));
			assertThat(answer.isError()).isFalse();
			assertThat(McpClients.text(answer)).contains("[[\"***\",\"***\",\"Berlin\",420.00]]");

			McpSchema.CallToolResult refused = McpClients.call(client, "db.query",
					Map.of("sql", "DELETE FROM workshop.customer"));
			assertThat(refused.isError()).isTrue();
			assertThat(McpClients.text(refused)).isEqualTo("Only SELECT is allowed");
		}
		assertThat(server.output()).contains("tool=db.query risk=READ").doesNotContain("example.com", "charon-demo");
	}

	@Test
	void anApprovedStatementChangesTheData() {
		try (McpSyncClient client = McpClients.approving(server).build()) {
			client.initialize();
			McpSchema.CallToolResult changed = McpClients.call(client, "db.execute", Map.of("sql",
					"UPDATE workshop.stock SET quantity = quantity + ? WHERE product_id = 3", "parameters", List.of("5")));
			assertThat(McpClients.text(changed)).isEqualTo("{\"changedRows\":1}");
			assertThat(McpClients.text(McpClients.call(client, "db.query",
					Map.of("sql", "SELECT quantity FROM workshop.stock WHERE product_id = 3")))).contains("[[5]]");
		}
	}

	@Test
	void tablesAreResources() {
		try (McpSyncClient client = McpClients.sdk(server, null).build()) {
			client.initialize();
			McpSchema.Resource stock = client.listResources().resources().stream()
					.filter(resource -> resource.uri().equals("db://workshop/stock")).findFirst().orElseThrow();
			assertThat(client.readResource(stock).contents()).hasSize(2).first()
					.isInstanceOfSatisfying(McpSchema.TextResourceContents.class,
							text -> assertThat(text.text()).contains("Finished pieces in the warehouse"));
		}
	}
}
