package de.ibikus.appa.charon.core.handler;

import de.ibikus.appa.charon.core.rpc.ClientInput;
import de.ibikus.appa.charon.core.rpc.McpMethodHandler;
import de.ibikus.appa.charon.core.rpc.Params;
import de.ibikus.appa.charon.core.rpc.RequestContext;
import de.ibikus.appa.charon.core.tool.ToolInvoker;
import tools.jackson.databind.node.ObjectNode;

/** {@code tools/call}. */
public final class ToolsCallHandler implements McpMethodHandler {

	private final ToolInvoker invoker;

	public ToolsCallHandler(ToolInvoker invoker) {
		this.invoker = invoker;
	}

	@Override
	public String method() {
		return "tools/call";
	}

	@Override
	public Object handle(ObjectNode params, RequestContext context) {
		return invoker.invoke(Params.requiredString(params, "name"), Params.optionalObject(params, "arguments"),
				context.withInput(ClientInput.of(params)));
	}
}
