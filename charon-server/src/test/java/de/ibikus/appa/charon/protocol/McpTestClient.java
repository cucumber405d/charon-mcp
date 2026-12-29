package de.ibikus.appa.charon.protocol;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import de.ibikus.appa.charon.testsupport.McpSchema;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * A small Streamable HTTP client that shows what is on the wire. Every message of the server is validated
 * against the official MCP schema.
 */
final class McpTestClient {

	static final JsonMapper MAPPER = JsonMapper.builder().build();
	private static final McpSchema SCHEMA = McpSchema.V2025_11_25;
	private static final Map<String, String> NOTIFICATIONS = Map.of("notifications/progress", "ProgressNotification",
			"notifications/message", "LoggingMessageNotification", "notifications/prompts/list_changed",
			"PromptListChangedNotification",
			"notifications/resources/list_changed", "ResourceListChangedNotification", "notifications/resources/updated",
			"ResourceUpdatedNotification");

	record Reply(int status, String contentType, String session, List<JsonNode> messages) {

		JsonNode last() {
			return messages.getLast();
		}
	}

	private final HttpClient http = HttpClient.newHttpClient();
	private final URI uri;
	/** Sent with every request; scenarios change them. */
	final Map<String, String> headers = new LinkedHashMap<>();

	McpTestClient(int port) {
		uri = URI.create("http://localhost:" + port + "/mcp");
		headers.put("Accept", "application/json, text/event-stream");
	}

	Reply initialize(String version) throws Exception {
		Reply reply = post("{\"jsonrpc\":\"2.0\",\"id\":0,\"method\":\"initialize\",\"params\":{\"protocolVersion\":\""
				+ version + "\",\"capabilities\":{},\"clientInfo\":{\"name\":\"bdd\",\"version\":\"1\"}}}");
		if (reply.session() != null) {
			headers.put("Mcp-Session-Id", reply.session());
			headers.put("MCP-Protocol-Version", reply.last().at("/result/protocolVersion").asString());
			post("{\"jsonrpc\":\"2.0\",\"method\":\"notifications/initialized\"}");
		}
		return reply;
	}

	Reply post(String body) throws Exception {
		return postAsync(body).get(20, TimeUnit.SECONDS);
	}

	CompletableFuture<Reply> postAsync(String body) {
		return http.sendAsync(request().header("Content-Type", "application/json")
				.POST(HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString())
				.thenApply(McpTestClient::reply);
	}

	Reply delete() throws IOException, InterruptedException {
		return reply(http.send(request().DELETE().build(), HttpResponse.BodyHandlers.ofString()));
	}

	/** Opens the stream for messages that belong to no request and collects them. */
	BlockingQueue<JsonNode> listen() throws IOException, InterruptedException {
		var response = http.send(request().GET().build(), HttpResponse.BodyHandlers.ofLines());
		assertThat(response.statusCode()).isEqualTo(200);
		BlockingQueue<JsonNode> received = new LinkedBlockingQueue<>();
		Thread.ofVirtual().start(() -> response.body().filter(line -> line.startsWith("data:"))
				.map(line -> valid(MAPPER.readTree(line.substring(5)))).forEach(received::add));
		return received;
	}

	private HttpRequest.Builder request() {
		HttpRequest.Builder builder = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(30));
		headers.forEach(builder::header);
		return builder;
	}

	private static Reply reply(HttpResponse<String> response) {
		String type = response.headers().firstValue("Content-Type").orElse("");
		List<JsonNode> messages;
		if (type.startsWith("text/event-stream")) {
			messages = Arrays.stream(response.body().split("\n")).filter(line -> line.startsWith("data:"))
					.map(line -> valid(MAPPER.readTree(line.substring(5)))).toList();
		} else if (!type.startsWith("application/json")) {
			messages = List.of();
		} else {
			messages = List.of(valid(MAPPER.readTree(response.body())));
		}
		return new Reply(response.statusCode(), type, response.headers().firstValue("Mcp-Session-Id").orElse(null),
				messages);
	}

	private static JsonNode valid(JsonNode message) {
		String definition = message.has("method") ? NOTIFICATIONS.get(message.get("method").asString())
				: message.has("error") ? "JSONRPCErrorResponse" : "JSONRPCResultResponse";
		// JSON-RPC wants "id": null for a parse error, the MCP schema does not know that case
		if (message.at("/error/code").asInt(0) != -32700) {
			assertThat(definition).as("%s", message).isNotNull();
			assertThat(SCHEMA.violations(definition, message)).as("%s", message).isEmpty();
		}
		return message;
	}
}
