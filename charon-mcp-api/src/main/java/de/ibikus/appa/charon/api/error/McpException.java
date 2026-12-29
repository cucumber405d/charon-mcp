package de.ibikus.appa.charon.api.error;

import java.util.Collection;
import java.util.Map;

/**
 * A protocol error: the request itself cannot be answered. It becomes a JSON-RPC error with {@link #code()}.
 * A tool that ran and failed is not a protocol error, see {@link ToolException}.
 */
public class McpException extends RuntimeException implements ClientSafeException {

	private static final long serialVersionUID = 1L;

	public static final int PARSE_ERROR = -32700;
	public static final int INVALID_REQUEST = -32600;
	public static final int METHOD_NOT_FOUND = -32601;
	public static final int INVALID_PARAMS = -32602;
	public static final int INTERNAL_ERROR = -32603;
	/** MCP 2025-11-25; revision 2026-07-28 uses {@link #INVALID_PARAMS} instead. */
	public static final int RESOURCE_NOT_FOUND = -32002;

	/** From MCP 2026-07-28: the HTTP headers and the body contradict each other. */
	public static final int HEADER_MISMATCH = -32020;
	/** From MCP 2026-07-28: the client has not declared an ability that the request needs. */
	public static final int MISSING_CLIENT_CAPABILITY = -32021;
	/** From MCP 2026-07-28: the client asks for a revision the server does not speak. */
	public static final int UNSUPPORTED_PROTOCOL_VERSION = -32022;

	/** Specific to Charon, outside of the range JSON-RPC and MCP reserve. Over HTTP the response has the status 403 and names the scopes. */
	public static final int INSUFFICIENT_SCOPE = -31403;

	private final int code;
	private final transient Map<String, Object> data;

	public McpException(int code, String message) {
		this(code, message, Map.of());
	}

	public McpException(int code, String message, Map<String, Object> data) {
		super(message);
		this.code = code;
		this.data = Map.copyOf(data);
	}

	public static McpException invalidParams(String message) {
		return new McpException(INVALID_PARAMS, message);
	}

	public static McpException resourceNotFound(String uri) {
		return new McpException(RESOURCE_NOT_FOUND, "Resource not found", Map.of("uri", uri));
	}

	/** The caller is known but lacks a scope; the client can ask the user for it and repeat the request. */
	public static McpException insufficientScope(Collection<String> required) {
		return new McpException(INSUFFICIENT_SCOPE, "Insufficient scope",
				Map.of("requiredScopes", required.stream().sorted().toList()));
	}

	public int code() {
		return code;
	}

	/** Additional details for the client; empty if there are none. */
	public Map<String, Object> data() {
		return data == null ? Map.of() : data;
	}
}
