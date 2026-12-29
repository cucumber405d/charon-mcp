package de.ibikus.appa.charon.core.rpc;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import de.ibikus.appa.charon.api.error.ClientSafeException;
import de.ibikus.appa.charon.api.error.McpException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * Takes one JSON-RPC message, finds the {@link McpMethodHandler} for its method and builds the response.
 * Independent of the transport.
 * <p>
 * Messages without a response (notifications and responses of the client) give an empty result. Bodies are
 * never logged: they may contain file contents and other user data.
 */
public final class McpDispatcher {

	private static final Logger log = LoggerFactory.getLogger(McpDispatcher.class);

	private final Map<String, McpMethodHandler> handlers = new HashMap<>();
	private final JsonMapper mapper;

	public McpDispatcher(List<McpMethodHandler> handlers, JsonMapper mapper) {
		this.mapper = mapper;
		for (McpMethodHandler handler : handlers) {
			if (this.handlers.putIfAbsent(handler.method(), handler) != null) {
				throw new IllegalStateException("Duplicate handler for MCP method: " + handler.method());
			}
		}
	}

	/** @return the response envelope, or empty if the message must not be answered */
	public Optional<ObjectNode> dispatch(JsonNode message, RequestContext context) {
		if (!(message instanceof ObjectNode request) || !"2.0".equals(stringOrNull(request.get("jsonrpc")))) {
			return Optional.of(invalidRequest(message));
		}
		if (!request.has("method") && (request.has("result") || request.has("error"))) {
			log.debug("Ignoring a response: the server has sent no requests");
			return Optional.empty();
		}
		String method = stringOrNull(request.get("method"));
		if (method == null || method.isBlank()) {
			return Optional.of(invalidRequest(request));
		}
		if (!request.has("id")) {
			log.debug("MCP notification method={}", method);
			return Optional.empty();
		}
		JsonNode id = validId(request);
		if (id == null) {
			return Optional.of(invalidRequest(request));
		}
		ObjectNode response = answer(id, method, request.get("params"), context);
		log.debug("MCP request method={} id={} error={}", method, id, response.at("/error/code").asString("-"));
		return Optional.of(response);
	}

	private ObjectNode answer(JsonNode id, String method, JsonNode params, RequestContext context) {
		McpMethodHandler handler = handlers.get(method);
		if (handler == null) {
			return JsonRpcMessages.error(id, McpException.METHOD_NOT_FOUND, "Method not found: " + method, Map.of());
		}
		try {
			return JsonRpcMessages.result(id, mapper.valueToTree(handler.handle(paramsObject(params), context)));
		} catch (McpException e) {
			return JsonRpcMessages.error(id, e.code(), e.getMessage(), e.data());
		} catch (RuntimeException e) {
			if (e instanceof ClientSafeException) {
				return JsonRpcMessages.error(id, McpException.INVALID_PARAMS, e.getMessage(), Map.of());
			}
			log.error("MCP request failed: method={} id={}", method, id, e);
			return JsonRpcMessages.error(id, McpException.INTERNAL_ERROR, "Internal error", Map.of());
		}
	}

	private ObjectNode paramsObject(JsonNode params) {
		if (params == null || params.isNull()) {
			return mapper.createObjectNode();
		}
		if (params instanceof ObjectNode object) {
			return object;
		}
		throw McpException.invalidParams("params must be an object");
	}

	private static ObjectNode invalidRequest(JsonNode message) {
		return JsonRpcMessages.error(validId(message), McpException.INVALID_REQUEST, "Invalid Request", Map.of());
	}

	/** MCP allows only strings and integers as id, not {@code null}. */
	private static JsonNode validId(JsonNode message) {
		JsonNode id = message.get("id");
		return id != null && (id.isString() || id.isIntegralNumber()) ? id : null;
	}

	private static String stringOrNull(JsonNode node) {
		return node != null && node.isString() ? node.stringValue() : null;
	}
}
