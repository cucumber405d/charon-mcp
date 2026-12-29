package de.ibikus.appa.charon.autoconfigure;

import de.ibikus.appa.charon.api.error.McpException;
import de.ibikus.appa.charon.core.tool.CallToolResult;
import de.ibikus.appa.charon.core.tool.ToolCall;
import de.ibikus.appa.charon.core.tool.ToolInterceptor;
import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationRegistry;

/** A timer and a span {@code mcp.tool.call} per tool call, with the tool and the outcome. */
final class ObservationInterceptor implements ToolInterceptor {

	private final ObservationRegistry registry;

	ObservationInterceptor(ObservationRegistry registry) {
		this.registry = registry;
	}

	@Override
	public CallToolResult intercept(ToolCall call, Chain chain) {
		Observation observation = Observation.createNotStarted("mcp.tool.call", registry)
				.contextualName("tool " + call.tool().name()).lowCardinalityKeyValue("tool", call.tool().name())
				.lowCardinalityKeyValue("outcome", "failed");
		return observation.observe(() -> {
			try {
				CallToolResult result = chain.proceed(call);
				observation.lowCardinalityKeyValue("outcome", result.isError() ? "error" : "ok");
				return result;
			} catch (McpException e) {
				observation.lowCardinalityKeyValue("outcome", "denied");
				throw e;
			}
		});
	}
}
