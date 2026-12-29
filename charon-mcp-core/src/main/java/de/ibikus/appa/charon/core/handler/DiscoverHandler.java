package de.ibikus.appa.charon.core.handler;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.fasterxml.jackson.annotation.JsonInclude;

import de.ibikus.appa.charon.core.rpc.Era;
import de.ibikus.appa.charon.core.rpc.McpMethodHandler;
import de.ibikus.appa.charon.core.rpc.ProtocolVersions;
import de.ibikus.appa.charon.core.rpc.RequestContext;
import tools.jackson.databind.node.ObjectNode;

/** {@code server/discover}: the revisions and capabilities of the server. A client may ask, but need not. */
public final class DiscoverHandler implements McpMethodHandler {

	@JsonInclude(JsonInclude.Include.NON_NULL)
	record Result(List<String> supportedVersions, Map<String, Object> capabilities, String instructions) {
	}

	private final Result result;

	public DiscoverHandler(ServerDescription server) {
		this.result = new Result(ProtocolVersions.ALL, server.capabilities(), server.instructions());
	}

	@Override
	public String method() {
		return "server/discover";
	}

	@Override
	public boolean supports(Era era) {
		return era == Era.MODERN;
	}

	@Override
	public Optional<Duration> cacheTtl() {
		return Optional.of(FIXED_UNTIL_RESTART);
	}

	@Override
	public Object handle(ObjectNode params, RequestContext context) {
		return result;
	}
}
