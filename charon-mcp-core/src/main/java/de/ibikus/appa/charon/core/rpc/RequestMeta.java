package de.ibikus.appa.charon.core.rpc;

import java.util.Map;

import de.ibikus.appa.charon.api.error.McpException;
import de.ibikus.appa.charon.api.tool.LogLevel;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * What a client of the {@link Era#MODERN} era says about itself in {@code params._meta} of every request.
 *
 * @param clientCapabilities what the client can do for this request
 * @param logLevel           lowest level of the log messages the client wants, {@code null} for none
 */
public record RequestMeta(String protocolVersion, ObjectNode clientCapabilities, LogLevel logLevel) {

	static final String PREFIX = "io.modelcontextprotocol/";
	private static final String VERSION = PREFIX + "protocolVersion";
	private static final String CAPABILITIES = PREFIX + "clientCapabilities";
	private static final String LOG_LEVEL = PREFIX + "logLevel";

	/** Whether the message names its revision, which no message of the legacy era does. */
	public static boolean isIn(JsonNode message) {
		return message.at("/params/_meta").has(VERSION);
	}

	/** @throws McpException invalid params if a required field is missing or malformed */
	public static RequestMeta of(JsonNode message) {
		if (!(message.at("/params/_meta") instanceof ObjectNode meta)) {
			throw McpException.invalidParams("Missing params._meta");
		}
		String version = Params.requiredString(meta, VERSION);
		if (!meta.has(CAPABILITIES)) {
			throw McpException.invalidParams("Missing params._meta." + CAPABILITIES);
		}
		return new RequestMeta(version, Params.optionalObject(meta, CAPABILITIES),
				meta.has(LOG_LEVEL) ? Params.logLevel(meta, LOG_LEVEL) : null);
	}

	/** @throws McpException if the server does not speak the revision without a session */
	public void requireSupportedVersion() {
		if (!ProtocolVersions.MODERN.contains(protocolVersion)) {
			throw new McpException(McpException.UNSUPPORTED_PROTOCOL_VERSION, "Unsupported protocol version",
					Map.of("supported", ProtocolVersions.ALL, "requested", protocolVersion));
		}
	}
}
