package de.ibikus.appa.charon.core.rpc;

import java.util.Map;

import de.ibikus.appa.charon.api.error.McpException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/** Builds JSON-RPC 2.0 response envelopes. */
public final class JsonRpcMessages {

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
	static ObjectNode error(JsonNode idOrNull, int code, String message, Map<String, Object> data) {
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

	/** The answer to a message that is not JSON; JSON-RPC requires {@code id: null} here. */
	public static ObjectNode parseError() {
		ObjectNode envelope = MAPPER.createObjectNode().put("jsonrpc", "2.0").putNull("id");
		envelope.putObject("error").put("code", McpException.PARSE_ERROR).put("message", "Parse error");
		return envelope;
	}
}
