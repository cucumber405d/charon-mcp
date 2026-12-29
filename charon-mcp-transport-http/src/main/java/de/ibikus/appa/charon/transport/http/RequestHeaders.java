package de.ibikus.appa.charon.transport.http;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import de.ibikus.appa.charon.api.error.McpException;
import de.ibikus.appa.charon.core.rpc.RequestMeta;
import jakarta.servlet.http.HttpServletRequest;
import tools.jackson.databind.JsonNode;

/**
 * The headers in which MCP 2026-07-28 repeats parts of the body, so that a proxy can route and filter requests without
 * reading it. They must not say anything else than the body, otherwise the proxy would allow one call and the server
 * execute another.
 */
final class RequestHeaders {

	private static final String BASE64_START = "=?base64?";
	private static final String BASE64_END = "?=";
	/** Methods with {@code Mcp-Name}, and the parameter it repeats. */
	private static final Map<String, String> NAMES = Map.of("tools/call", "name", "prompts/get", "name",
			"resources/read", "uri");

	private RequestHeaders() {
	}

	/** @throws McpException header mismatch */
	static void check(HttpServletRequest request, JsonNode message, RequestMeta meta) {
		String method = message.path("method").asString("");
		require(request, McpHttpController.VERSION_HEADER, meta.protocolVersion(), false);
		require(request, "Mcp-Method", method, false);
		JsonNode name = NAMES.containsKey(method) ? message.path("params").path(NAMES.get(method)) : null;
		// A missing name is an error of the parameters
		if (name != null && name.isString()) {
			require(request, "Mcp-Name", name.stringValue(), true);
		}
	}

	private static void require(HttpServletRequest request, String header, String expected, boolean mayBeEncoded) {
		List<String> values = Collections.list(request.getHeaders(header));
		if (values.size() != 1) {
			throw mismatch((values.isEmpty() ? "missing header " : "repeated header ") + header);
		}
		String value = mayBeEncoded ? decode(values.getFirst()) : values.getFirst();
		if (!expected.equals(value)) {
			throw mismatch(header + " does not match the body");
		}
	}

	/** @return {@code null} if the encoding is broken */
	private static String decode(String value) {
		if (!value.startsWith(BASE64_START) || !value.endsWith(BASE64_END)
				|| value.length() < BASE64_START.length() + BASE64_END.length()) {
			return value;
		}
		try {
			return new String(Base64.getDecoder()
					.decode(value.substring(BASE64_START.length(), value.length() - BASE64_END.length())),
					StandardCharsets.UTF_8);
		} catch (IllegalArgumentException e) {
			return null;
		}
	}

	private static McpException mismatch(String reason) {
		return new McpException(McpException.HEADER_MISMATCH, "Header mismatch: " + reason);
	}
}
