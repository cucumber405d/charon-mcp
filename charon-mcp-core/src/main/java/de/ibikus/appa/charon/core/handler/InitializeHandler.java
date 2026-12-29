package de.ibikus.appa.charon.core.handler;

import java.util.Map;

import com.fasterxml.jackson.annotation.JsonInclude;

import de.ibikus.appa.charon.core.rpc.Era;
import de.ibikus.appa.charon.core.rpc.McpMethodHandler;
import de.ibikus.appa.charon.core.rpc.Params;
import de.ibikus.appa.charon.core.rpc.ProtocolVersions;
import de.ibikus.appa.charon.core.rpc.RequestContext;
import de.ibikus.appa.charon.core.rpc.ServerInfo;
import tools.jackson.databind.node.ObjectNode;

/**
 * {@code initialize}: negotiates the revision and describes the server. A client that asks for an unsupported revision
 * gets the latest one with sessions and decides itself whether to go on. The transport creates the session.
 */
public final class InitializeHandler implements McpMethodHandler {

	public static final String METHOD = "initialize";

	@JsonInclude(JsonInclude.Include.NON_NULL)
	record Result(String protocolVersion, Map<String, Object> capabilities, ServerInfo serverInfo,
			String instructions) {
	}

	private final ServerDescription server;

	public InitializeHandler(ServerDescription server) {
		this.server = server;
	}

	@Override
	public String method() {
		return METHOD;
	}

	@Override
	public boolean supports(Era era) {
		return era == Era.LEGACY;
	}

	@Override
	public Object handle(ObjectNode params, RequestContext context) {
		String requested = Params.requiredString(params, "protocolVersion");
		String version = ProtocolVersions.LEGACY.contains(requested) ? requested : ProtocolVersions.LEGACY.getFirst();
		return new Result(version, server.capabilities(), server.info(), server.instructions());
	}
}
