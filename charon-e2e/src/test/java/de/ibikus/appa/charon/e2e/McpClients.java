package de.ibikus.appa.charon.e2e;

import java.time.Duration;
import java.util.Map;

import io.modelcontextprotocol.client.McpClient;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.client.transport.HttpClientStreamableHttpTransport;
import io.modelcontextprotocol.spec.McpSchema;

/** The official Java SDK as client. */
final class McpClients {

	private McpClients() {
	}

	/** @param credential API key or access token; {@code null} for none */
	static McpClient.SyncSpec sdk(CharonProcess server, String credential) {
		var transport = HttpClientStreamableHttpTransport.builder(server.url).endpoint("/mcp");
		if (credential != null) {
			transport.httpRequestCustomizer((request, method, uri, body, context) -> request.header("Authorization",
					"Bearer " + credential));
		}
		return McpClient.sync(transport.build()).requestTimeout(Duration.ofSeconds(10));
	}

	static McpSchema.CallToolResult call(McpSyncClient client, String tool, Map<String, Object> arguments) {
		return client.callTool(McpSchema.CallToolRequest.builder(tool).arguments(arguments).build());
	}

	static String text(McpSchema.CallToolResult result) {
		return ((McpSchema.TextContent) result.content().getFirst()).text();
	}
}
