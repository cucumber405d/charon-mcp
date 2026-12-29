package de.ibikus.appa.charon.core.handler;

import de.ibikus.appa.charon.core.prompt.PromptRegistry;
import de.ibikus.appa.charon.core.rpc.McpMethodHandler;
import de.ibikus.appa.charon.core.rpc.Params;
import de.ibikus.appa.charon.core.rpc.RequestContext;
import tools.jackson.databind.node.ObjectNode;

/** {@code prompts/get}. */
public final class PromptsGetHandler implements McpMethodHandler {

	private final PromptRegistry registry;

	public PromptsGetHandler(PromptRegistry registry) {
		this.registry = registry;
	}

	@Override
	public String method() {
		return "prompts/get";
	}

	@Override
	public Object handle(ObjectNode params, RequestContext context) {
		return registry.get(Params.requiredString(params, "name"), Params.strings(params, "arguments"), context);
	}
}
