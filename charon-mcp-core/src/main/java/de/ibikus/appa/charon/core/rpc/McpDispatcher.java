package de.ibikus.appa.charon.core.rpc;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import de.ibikus.appa.charon.api.error.ClientSafeException;
import de.ibikus.appa.charon.api.error.McpException;
import de.ibikus.appa.charon.core.session.CancellationSource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * Takes one JSON-RPC message, finds the {@link McpMethodHandler} for its method and builds the response.
 * Independent of the transport.
 * <p>
 * Messages without a response (notifications, responses of the client, cancelled requests) give an empty
 * result. Bodies are never logged: they may contain file contents and other user data.
 */
public final class McpDispatcher {

	private static final Logger log = LoggerFactory.getLogger(McpDispatcher.class);

	private final Map<String, McpMethodHandler> handlers = new HashMap<>();
	private final Map<String, McpNotificationHandler> notificationHandlers = new HashMap<>();
	private final ObjectNode serverInfo;
	private final JsonMapper mapper;

	public McpDispatcher(List<McpMethodHandler> handlers, List<McpNotificationHandler> notificationHandlers,
			ServerInfo serverInfo, JsonMapper mapper) {
		this.serverInfo = mapper.valueToTree(serverInfo);
		this.mapper = mapper;
		for (McpMethodHandler handler : handlers) {
			if (this.handlers.putIfAbsent(handler.method(), handler) != null) {
				throw new IllegalStateException("Duplicate handler for MCP method: " + handler.method());
			}
		}
		for (McpNotificationHandler handler : notificationHandlers) {
			if (this.notificationHandlers.putIfAbsent(handler.method(), handler) != null) {
				throw new IllegalStateException("Duplicate handler for MCP notification: " + handler.method());
			}
		}
	}

	/** @return the response envelope, or empty if the message must not be answered */
	public Optional<ObjectNode> dispatch(JsonNode message, RequestContext context) {
		if (!(message instanceof ObjectNode request) || !"2.0".equals(stringOrNull(request.get("jsonrpc")))) {
			return Optional.of(invalidRequest(message));
		}
		if (!request.has("method") && (request.has("result") || request.has("error"))) {
			context.session().ifPresent(session -> session.respond(request));
			return Optional.empty();
		}
		String method = stringOrNull(request.get("method"));
		if (method == null || method.isBlank()) {
			return Optional.of(invalidRequest(request));
		}
		if (!request.has("id")) {
			handleNotification(method, request.get("params"), context);
			return Optional.empty();
		}
		JsonNode id = validId(request);
		if (id == null) {
			return Optional.of(invalidRequest(request));
		}
		CancellationSource cancellation = context.session().map(session -> session.begin(id))
				.orElseGet(() -> Optional.of(context.cancellation())).orElse(null);
		if (cancellation == null) {
			return Optional.of(JsonRpcMessages.error(id, McpException.INVALID_REQUEST,
					"A request with this id is already running", Map.of()));
		}
		ObjectNode response;
		try {
			JsonNode params = request.get("params");
			response = answer(id, method, params, context.forRequest(id, progressToken(params), cancellation));
		} finally {
			context.session().ifPresent(session -> session.end(id));
		}
		if (cancellation.isCancelled()) {
			log.debug("MCP request method={} id={} was cancelled", method, id);
			return Optional.empty();
		}
		log.debug("MCP request method={} id={} error={}", method, id, response.at("/error/code").asString("-"));
		return Optional.of(response);
	}

	private ObjectNode answer(JsonNode id, String method, JsonNode params, RequestContext context) {
		McpMethodHandler handler = handlers.get(method);
		if (handler == null || !handler.supports(context.era())) {
			return JsonRpcMessages.error(id, McpException.METHOD_NOT_FOUND, "Method not found: " + method, Map.of());
		}
		try {
			JsonNode result = mapper.valueToTree(handler.handle(paramsObject(params), context));
			if (context.era() == Era.MODERN) {
				complete((ObjectNode) result, handler);
			}
			return JsonRpcMessages.result(id, result);
		} catch (McpException e) {
			// The modern era has no code of its own for a resource that does not exist
			boolean replace = context.era() == Era.MODERN && e.code() == McpException.RESOURCE_NOT_FOUND;
			return JsonRpcMessages.error(id, replace ? McpException.INVALID_PARAMS : e.code(), e.getMessage(), e.data());
		} catch (RuntimeException e) {
			if (e instanceof ClientSafeException) {
				return JsonRpcMessages.error(id, McpException.INVALID_PARAMS, e.getMessage(), Map.of());
			}
			log.error("MCP request failed: method={} id={}", method, id, e);
			return JsonRpcMessages.error(id, McpException.INTERNAL_ERROR, "Internal error", Map.of());
		}
	}

	/** Adds what every result of the modern era has. */
	private void complete(ObjectNode result, McpMethodHandler handler) {
		result.withObject("/_meta").set(RequestMeta.PREFIX + "serverInfo", serverInfo.deepCopy());
		if (result.has("resultType")) {
			// More input is required: nothing that may be used again
			return;
		}
		result.put("resultType", "complete");
		// Always private: which entries exist can depend on the caller, and a shared cache would bypass the login
		handler.cacheTtl().ifPresent(ttl -> result.put("ttlMs", ttl.toMillis()).put("cacheScope", "private"));
	}

	private void handleNotification(String method, JsonNode params, RequestContext context) {
		log.debug("MCP notification method={}", method);
		McpNotificationHandler handler = notificationHandlers.get(method);
		if (handler == null) {
			return;
		}
		try {
			handler.handle(paramsObject(params), context);
		} catch (RuntimeException e) {
			log.warn("MCP notification failed: method={}", method, e);
		}
	}

	private static JsonNode progressToken(JsonNode params) {
		JsonNode token = params == null ? null : params.path("_meta").get("progressToken");
		return token != null && (token.isString() || token.isIntegralNumber()) ? token : null;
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
