package de.ibikus.appa.charon.core.rpc;

import java.util.Map;

import de.ibikus.appa.charon.api.error.McpException;
import de.ibikus.appa.charon.api.tool.LogLevel;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/** Builds JSON-RPC 2.0 messages of the server. */
public final class JsonRpcMessages {

	public static final String SUBSCRIPTION_ID = RequestMeta.PREFIX + "subscriptionId";

	private static final JsonMapper MAPPER = JsonMapper.builder().build();

	private JsonRpcMessages() {
	}

	static ObjectNode result(JsonNode id, JsonNode result) {
		ObjectNode envelope = MAPPER.createObjectNode().put("jsonrpc", "2.0");
		envelope.set("id", id);
		envelope.set("result", result);
		return envelope;
	}

	/** @param idOrNull id of the request; {@code null} if it could not be read, the envelope then has no id */
	public static ObjectNode error(JsonNode idOrNull, int code, String message, Map<String, Object> data) {
		ObjectNode envelope = MAPPER.createObjectNode().put("jsonrpc", "2.0");
		if (idOrNull != null) {
			envelope.set("id", idOrNull);
		}
		ObjectNode error = envelope.putObject("error").put("code", code).put("message", message);
		if (!data.isEmpty()) {
			error.set("data", MAPPER.valueToTree(data));
		}
		return envelope;
	}

	static ObjectNode request(JsonNode id, String method, ObjectNode params) {
		ObjectNode message = notification(method, params);
		message.set("id", id);
		return message;
	}

	/** The server no longer waits for the response to its request. */
	static ObjectNode cancelled(JsonNode requestId) {
		ObjectNode params = MAPPER.createObjectNode();
		params.set("requestId", requestId);
		return notification("notifications/cancelled", params);
	}

	/** @param params {@code null} if the notification has none */
	private static ObjectNode notification(String method, ObjectNode params) {
		ObjectNode message = MAPPER.createObjectNode().put("jsonrpc", "2.0").put("method", method);
		if (params != null) {
			message.set("params", params);
		}
		return message;
	}

	public static ObjectNode promptsChanged() {
		return notification("notifications/prompts/list_changed", null);
	}

	public static ObjectNode resourcesChanged() {
		return notification("notifications/resources/list_changed", null);
	}

	/** @param accepted the kinds of notifications the client will get */
	public static ObjectNode subscribed(Map<String, Object> accepted) {
		ObjectNode params = MAPPER.createObjectNode();
		params.set("notifications", MAPPER.valueToTree(accepted));
		return notification("notifications/subscriptions/acknowledged", params);
	}

	/** The same notification, marked with the id of the {@code subscriptions/listen} request it answers. */
	public static ObjectNode forSubscription(JsonNode requestId, ObjectNode notification) {
		ObjectNode marked = notification.deepCopy();
		marked.withObject("/params/_meta").set(SUBSCRIPTION_ID, requestId);
		return marked;
	}

	public static ObjectNode resourceUpdated(String uri) {
		return notification("notifications/resources/updated", MAPPER.createObjectNode().put("uri", uri));
	}

	static ObjectNode progress(JsonNode token, double progress, Double total, String text) {
		ObjectNode params = MAPPER.createObjectNode();
		params.set("progressToken", token);
		params.put("progress", progress);
		if (total != null) {
			params.put("total", total);
		}
		if (text != null) {
			params.put("message", text);
		}
		return notification("notifications/progress", params);
	}

	static ObjectNode logMessage(LogLevel level, String logger, Object data) {
		ObjectNode params = MAPPER.createObjectNode();
		params.set("level", MAPPER.valueToTree(level));
		params.put("logger", logger);
		params.set("data", MAPPER.valueToTree(data));
		return notification("notifications/message", params);
	}

	/** The answer to a message that is not JSON; JSON-RPC requires {@code id: null} here. */
	public static ObjectNode parseError() {
		ObjectNode envelope = MAPPER.createObjectNode().put("jsonrpc", "2.0").putNull("id");
		envelope.putObject("error").put("code", McpException.PARSE_ERROR).put("message", "Parse error");
		return envelope;
	}
}
