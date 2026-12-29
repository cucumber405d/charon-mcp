package de.ibikus.appa.charon.core.handler;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

import de.ibikus.appa.charon.api.content.ResourceContents;
import de.ibikus.appa.charon.core.resource.ResourceRegistry;
import de.ibikus.appa.charon.core.rpc.McpMethodHandler;
import de.ibikus.appa.charon.core.rpc.Params;
import de.ibikus.appa.charon.core.rpc.RequestContext;
import tools.jackson.databind.node.ObjectNode;

/** {@code resources/read}. */
public final class ResourcesReadHandler implements McpMethodHandler {

	record Result(List<ResourceContents> contents) {
	}

	private final ResourceRegistry registry;

	public ResourcesReadHandler(ResourceRegistry registry) {
		this.registry = registry;
	}

	@Override
	public String method() {
		return "resources/read";
	}

	/** No time: a client that wants to hear about changes subscribes to them. */
	@Override
	public Optional<Duration> cacheTtl() {
		return Optional.of(Duration.ZERO);
	}

	@Override
	public Object handle(ObjectNode params, RequestContext context) {
		return new Result(registry.read(Params.requiredString(params, "uri"), context));
	}
}
