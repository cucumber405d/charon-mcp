package de.ibikus.appa.charon.e2e;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.modelcontextprotocol.client.McpSyncClient;
import tools.jackson.databind.JsonNode;

/** From the login page to a tool call, and across a restart of the server. */
class OAuthIT {

	private static final String[] ARGUMENTS = { "--mcp.auth.mode=oauth", "--mcp.security.users[0].username=dante",
			"--mcp.security.users[0].password=e2e-password" };

	@TempDir
	private Path directory;

	@Test
	void aTokenCarriesTheApprovedScopesAndSurvivesARestart() throws Exception {
		int port;
		JsonNode token;
		try (CharonProcess server = CharonProcess.start(directory, ARGUMENTS)) {
			port = server.port;
			Files.writeString(directory.resolve("data/sandbox/hello.txt"), "hello oauth");
			assertThatThrownBy(() -> connect(server, "invalid")).isNotNull();

			// The client asks for write access, the user refuses it
			token = new OAuthLogin(server.url).login("dante", "e2e-password",
					List.of("openid", "mcp", "files:read", "files:write"), List.of("mcp", "files:read"));
			assertThat(token.get("scope").asString().split(" ")).containsExactlyInAnyOrder("openid", "mcp", "files:read");

			assertThatThrownBy(() -> connect(server, token(token, "id_token"))).isNotNull();
			try (McpSyncClient client = connect(server, token(token, "access_token"))) {
				assertThat(McpClients.text(McpClients.call(client, "fs.read_file", Map.of("path", "hello.txt"))))
						.contains("hello oauth");
				assertThatThrownBy(() -> McpClients.call(client, "fs.delete_file", Map.of("path", "hello.txt")))
						.isNotNull();
			}
			assertThat(directory.resolve("data/sandbox/hello.txt")).exists();
			assertThat(server.output()).contains("tool=fs.read_file risk=READ caller=dante outcome=ok",
					"tool=fs.delete_file risk=DESTRUCTIVE caller=dante outcome=denied");
		}

		try (CharonProcess restarted = CharonProcess.start(port, directory, ARGUMENTS);
				McpSyncClient client = connect(restarted, token(token, "access_token"))) {
			assertThat(client.listTools().tools()).isNotEmpty();
		}
	}

	private static McpSyncClient connect(CharonProcess server, String credential) {
		McpSyncClient client = McpClients.sdk(server, credential).build();
		client.initialize();
		return client;
	}

	private static String token(JsonNode response, String name) {
		return response.get(name).asString();
	}
}
