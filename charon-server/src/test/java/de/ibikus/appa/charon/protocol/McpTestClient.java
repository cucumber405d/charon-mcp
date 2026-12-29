package de.ibikus.appa.charon.protocol;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Arrays;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import de.ibikus.appa.charon.testsupport.HttpContract;
import de.ibikus.appa.charon.testsupport.McpSchema;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * A small Streamable HTTP client that shows what is on the wire. Every message of the server is validated against the
 * official MCP schema of the revision the client speaks, every exchange against the OpenAPI contract.
 */
final class McpTestClient {

	static final JsonMapper MAPPER = JsonMapper.builder().build();
	private static final String META = "io.modelcontextprotocol/";
	private static final Map<String, String> NOTIFICATIONS = Map.of("notifications/progress", "ProgressNotification",
			"notifications/message", "LoggingMessageNotification", "notifications/prompts/list_changed",
			"PromptListChangedNotification",
			"notifications/resources/list_changed", "ResourceListChangedNotification", "notifications/resources/updated",
			"ResourceUpdatedNotification", "notifications/subscriptions/acknowledged",
			"SubscriptionsAcknowledgedNotification", "elicitation/create", "ElicitRequest", "notifications/cancelled",
			"CancelledNotification");
	private static final Map<String, String> MODERN_RESULTS = Map.of("server/discover", "DiscoverResult", "tools/list",
			"ListToolsResult", "tools/call", "CallToolResult", "resources/list", "ListResourcesResult",
			"resources/templates/list", "ListResourceTemplatesResult", "resources/read", "ReadResourceResult",
			"prompts/list", "ListPromptsResult", "prompts/get", "GetPromptResult", "completion/complete",
			"CompleteResult");
	private static final Map<Integer, String> MODERN_ERRORS = Map.of(-32020, "HeaderMismatchError", -32021,
			"MissingRequiredClientCapabilityError", -32022,
			"UnsupportedProtocolVersionError");

	record Reply(int status, String contentType, String session, List<JsonNode> messages) {

		JsonNode last() {
			return messages.getLast();
		}
	}

	private final HttpClient http = HttpClient.newHttpClient();
	private final URI uri;
	/** The revision without sessions, {@code null} for a client with a session. */
	private final String modernRevision;
	/** Sent with every request, {@code null} to leave out a header; scenarios change them. */
	final Map<String, String> headers = new LinkedHashMap<>();
	/** What the client declares, JSON. */
	String capabilities = "{}";
	/** What the user answers to questions during a call with a session, an {@code ElicitResult}. */
	String answer;

	private McpTestClient(int port, String modernRevision) {
		this.uri = URI.create("http://localhost:" + port + "/mcp");
		this.modernRevision = modernRevision;
		headers.put("Accept", "application/json, text/event-stream");
	}

	static McpTestClient withSession(int port) {
		return new McpTestClient(port, null);
	}

	static McpTestClient modern(int port, String revision) {
		return new McpTestClient(port, revision);
	}

	boolean isModern() {
		return modernRevision != null;
	}

	Reply initialize(String version) throws Exception {
		Reply reply = post("{\"jsonrpc\":\"2.0\",\"id\":0,\"method\":\"initialize\",\"params\":{\"protocolVersion\":\""
				+ version + "\",\"capabilities\":" + capabilities + ",\"clientInfo\":{\"name\":\"bdd\",\"version\":\"1\"}}}");
		if (reply.session() != null) {
			headers.put("Mcp-Session-Id", reply.session());
			headers.put("MCP-Protocol-Version", reply.last().at("/result/protocolVersion").asString());
			post("{\"jsonrpc\":\"2.0\",\"method\":\"notifications/initialized\"}");
		}
		return reply;
	}

	Reply request(int id, String method, String params) throws Exception {
		return requestAsync(id, method, params).get(20, TimeUnit.SECONDS);
	}

	CompletableFuture<Reply> requestAsync(int id, String method, String params) {
		String message = message(id, method, params);
		return http.sendAsync(httpRequest(method, message), HttpResponse.BodyHandlers.ofLines())
				.thenApplyAsync(response -> {
					Reply reply = reply(response,
							response.body().peek(this::answerQuestion).collect(Collectors.joining("\n")), method);
					if (reply.messages().stream().anyMatch(answer -> answer.has("result"))) {
						HttpContract.checkRequest("POST", "/mcp", MAPPER.readTree(message));
					}
					return reply;
				});
	}

	private void answerQuestion(String line) {
		if (answer == null || !line.startsWith("data:")) {
			return;
		}
		JsonNode message = MAPPER.readTree(line.substring(5));
		if (message.has("id") && message.has("method")) {
			ObjectNode response = MAPPER.createObjectNode().put("jsonrpc", "2.0");
			response.set("id", message.get("id"));
			response.set("result", MAPPER.readTree(answer));
			try {
				assertThat(post(response.toString()).status()).isEqualTo(202);
			} catch (Exception e) {
				throw new IllegalStateException(e);
			}
		}
	}

	/** Sends a request, waits for the first bytes of the event stream and closes the connection. */
	void requestAndDisconnect(int id, String method, String params) throws Exception {
		var response = http.send(httpRequest(method, message(id, method, params)),
				HttpResponse.BodyHandlers.ofInputStream());
		try (InputStream body = response.body()) {
			assertThat(body.read()).isNotNegative();
		}
	}

	private String message(int id, String method, String params) {
		ObjectNode message = MAPPER.createObjectNode().put("jsonrpc", "2.0").put("id", id).put("method", method);
		ObjectNode all = (ObjectNode) MAPPER.readTree(params);
		message.set("params", all);
		if (modernRevision != null) {
			ObjectNode meta = all.withObject("/_meta");
			meta.put(META + "protocolVersion", modernRevision);
			meta.set(META + "clientCapabilities", MAPPER.readTree(capabilities));
		}
		return message.toString();
	}

	private HttpRequest httpRequest(String method, String message) {
		Map<String, String> derived = new LinkedHashMap<>();
		if (modernRevision != null) {
			derived.put("MCP-Protocol-Version", modernRevision);
			derived.put("Mcp-Method", method);
			String name = MAPPER.readTree(message).path("params").path(method.equals("resources/read") ? "uri" : "name").asString(null);
			if (name != null) {
				derived.put("Mcp-Name", "=?base64?"
						+ Base64.getEncoder().encodeToString(name.getBytes(StandardCharsets.UTF_8)) + "?=");
			}
		}
		return post(message, derived);
	}

	/** Sends the body as it is. */
	Reply post(String body) throws Exception {
		Map<String, String> derived = modernRevision == null ? Map.of() : Map.of("MCP-Protocol-Version", modernRevision);
		HttpResponse<String> response = http.send(post(body, derived), HttpResponse.BodyHandlers.ofString());
		return reply(response, response.body(), null);
	}

	Reply delete() throws IOException, InterruptedException {
		HttpResponse<String> response = http.send(builder(Map.of()).DELETE().build(),
				HttpResponse.BodyHandlers.ofString());
		return reply(response, response.body(), null);
	}

	/** Opens the stream for messages that belong to no request and collects them. */
	BlockingQueue<JsonNode> listen() throws IOException, InterruptedException {
		return collect(builder(Map.of()).GET().build());
	}

	/** The same for a client without session. */
	BlockingQueue<JsonNode> listen(String filter) throws IOException, InterruptedException {
		return collect(httpRequest("subscriptions/listen",
				message(99, "subscriptions/listen", "{\"notifications\":" + filter + "}")));
	}

	private BlockingQueue<JsonNode> collect(HttpRequest request) throws IOException, InterruptedException {
		var response = http.send(request, HttpResponse.BodyHandlers.ofLines());
		assertThat(response.statusCode()).isEqualTo(200);
		BlockingQueue<JsonNode> received = new LinkedBlockingQueue<>();
		Thread.ofVirtual().start(() -> response.body().filter(line -> line.startsWith("data:"))
				.map(line -> valid(MAPPER.readTree(line.substring(5)), null)).peek(message -> check(response, List.of(message)))
				.forEach(received::add));
		return received;
	}

	private HttpRequest post(String body, Map<String, String> derived) {
		return builder(derived).header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(body))
				.build();
	}

	/** The headers a scenario has set win. */
	private HttpRequest.Builder builder(Map<String, String> derived) {
		Map<String, String> all = new LinkedHashMap<>(derived);
		all.putAll(headers);
		all.values().removeIf(Objects::isNull);
		HttpRequest.Builder builder = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(30));
		all.forEach(builder::header);
		return builder;
	}

	private Reply reply(HttpResponse<?> response, String body, String method) {
		String type = response.headers().firstValue("Content-Type").orElse("");
		List<JsonNode> messages;
		if (type.startsWith("text/event-stream")) {
			messages = Arrays.stream(body.split("\n")).filter(line -> line.startsWith("data:"))
					.map(line -> valid(MAPPER.readTree(line.substring(5)), method)).toList();
		} else if (!type.startsWith("application/json")) {
			messages = List.of();
		} else {
			messages = List.of(valid(MAPPER.readTree(body), method));
		}
		check(response, messages);
		return new Reply(response.statusCode(), type, response.headers().firstValue("Mcp-Session-Id").orElse(null),
				messages);
	}

	private static void check(HttpResponse<?> response, List<JsonNode> messages) {
		HttpContract.checkResponse(response.request().method(), "/mcp", response.statusCode(),
				response.headers().firstValue("Content-Type").orElse(""), List.copyOf(response.headers().map().keySet()), messages);
	}

	private JsonNode valid(JsonNode message, String method) {
		int error = message.at("/error/code").asInt(0);
		boolean modern = modernRevision != null;
		String definition;
		if (message.has("method")) {
			definition = NOTIFICATIONS.get(message.get("method").asString());
		} else if (message.has("error")) {
			definition = modern ? MODERN_ERRORS.getOrDefault(error, "JSONRPCErrorResponse") : "JSONRPCErrorResponse";
		} else {
			definition = "JSONRPCResultResponse";
		}
		// JSON-RPC wants "id": null for a parse error, the MCP schema does not know that case
		if (error != -32700) {
			check(modern, definition, message);
		}
		if (modern && message.has("result") && MODERN_RESULTS.containsKey(method)) {
			boolean asks = message.at("/result/resultType").asString("").equals("input_required");
			check(true, asks ? "InputRequiredResult" : MODERN_RESULTS.get(method), message.get("result"));
		}
		return message;
	}

	private static void check(boolean modern, String definition, JsonNode json) {
		assertThat(definition).as("%s", json).isNotNull();
		McpSchema schema = modern ? McpSchema.V2026_07_28 : McpSchema.V2025_11_25;
		assertThat(schema.violations(definition, json)).as("%s %s", definition, json).isEmpty();
	}
}
