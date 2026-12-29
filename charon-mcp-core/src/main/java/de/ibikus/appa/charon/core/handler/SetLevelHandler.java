package de.ibikus.appa.charon.core.handler;

import java.util.Map;

import de.ibikus.appa.charon.api.tool.LogLevel;
import de.ibikus.appa.charon.core.rpc.Era;
import de.ibikus.appa.charon.core.rpc.McpMethodHandler;
import de.ibikus.appa.charon.core.rpc.Params;
import de.ibikus.appa.charon.core.rpc.RequestContext;
import tools.jackson.databind.node.ObjectNode;

/** {@code logging/setLevel}: the lowest level of log messages the client wants in this session. */
public final class SetLevelHandler implements McpMethodHandler {

	@Override
	public String method() {
		return "logging/setLevel";
	}

	@Override
	public boolean supports(Era era) {
		return era == Era.LEGACY;
	}

	@Override
	public Object handle(ObjectNode params, RequestContext context) {
		LogLevel level = Params.logLevel(params, "level");
		context.session().ifPresent(session -> session.setLogLevel(level));
		return Map.of();
	}
}
