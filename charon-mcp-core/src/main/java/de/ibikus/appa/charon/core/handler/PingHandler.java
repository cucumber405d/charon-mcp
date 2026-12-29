package de.ibikus.appa.charon.core.handler;

import java.util.Map;

import de.ibikus.appa.charon.core.rpc.Era;
import de.ibikus.appa.charon.core.rpc.McpMethodHandler;
import de.ibikus.appa.charon.core.rpc.RequestContext;
import tools.jackson.databind.node.ObjectNode;

/** {@code ping}. */
public final class PingHandler implements McpMethodHandler {

	@Override
	public String method() {
		return "ping";
	}

	@Override
	public boolean supports(Era era) {
		return era == Era.LEGACY;
	}

	@Override
	public Object handle(ObjectNode params, RequestContext context) {
		return Map.of();
	}
}
