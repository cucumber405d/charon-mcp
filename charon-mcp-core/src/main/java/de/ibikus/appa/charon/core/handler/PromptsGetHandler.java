package de.ibikus.appa.charon.core.handler;

import java.util.LinkedHashMap;
import java.util.Map;

import de.ibikus.appa.charon.api.error.McpException;
import de.ibikus.appa.charon.core.prompt.PromptRegistry;
import de.ibikus.appa.charon.core.rpc.McpMethodHandler;
import de.ibikus.appa.charon.core.rpc.Params;
import de.ibikus.appa.charon.core.rpc.RequestContext;
import tools.jackson.databind.node.ObjectNode;

/** {@code prompts/get}. MCP transmits arguments as strings; numbers and booleans are accepted as well. */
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
		Map<String, String> arguments = new LinkedHashMap<>();
		Params.optionalObject(params, "arguments").properties().forEach(entry -> {
			if (entry.getValue().isContainer()) {
				throw McpException.invalidParams("Prompt argument '" + entry.getKey() + "' must be a string");
			}
			if (!entry.getValue().isNull()) {
				arguments.put(entry.getKey(), entry.getValue().asString());
			}
		});
		return registry.get(Params.requiredString(params, "name"), arguments);
	}
}
