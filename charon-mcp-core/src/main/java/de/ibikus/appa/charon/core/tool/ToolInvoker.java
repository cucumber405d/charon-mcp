package de.ibikus.appa.charon.core.tool;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import de.ibikus.appa.charon.api.content.Content;
import de.ibikus.appa.charon.api.error.ClientSafeException;
import de.ibikus.appa.charon.api.tool.ToolContext;
import de.ibikus.appa.charon.api.tool.ToolResult;
import de.ibikus.appa.charon.core.schema.JsonSchemas;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * Calls a tool: policy, {@link ToolInterceptor}s, validation of the arguments, binding, call, validation of the
 * structured result.
 * <p>
 * An unknown or denied tool and a missing scope are protocol errors. Everything that fails afterwards is a result with
 * {@code isError: true}; only messages of {@link ClientSafeException}s reach the client.
 */
public final class ToolInvoker {

	private static final Logger log = LoggerFactory.getLogger(ToolInvoker.class);

	private final ToolRegistry registry;
	private final JsonMapper mapper;
	private final List<ToolInterceptor> interceptors;

	public ToolInvoker(ToolRegistry registry, JsonMapper mapper, List<ToolInterceptor> interceptors) {
		this.registry = registry;
		this.mapper = mapper;
		this.interceptors = List.copyOf(interceptors);
	}

	public CallToolResult invoke(String name, ObjectNode arguments, ToolContext context) {
		RegisteredTool<?, ?> tool = registry.require(name);
		ToolInterceptor.Chain chain = call -> execute(tool, call.arguments(), call.context());
		for (ToolInterceptor interceptor : interceptors.reversed()) {
			ToolInterceptor.Chain next = chain;
			chain = call -> interceptor.intercept(call, next);
		}
		return chain.proceed(new ToolCall(tool.descriptor(), arguments, context));
	}

	private CallToolResult execute(RegisteredTool<?, ?> tool, ObjectNode arguments, ToolContext context) {
		String name = tool.definition().name();
		try {
			return call(tool, arguments, context);
		} catch (RuntimeException e) {
			if (context.cancellation().isCancelled()) {
				log.debug("Tool '{}' stopped after cancellation", name);
				return CallToolResult.error("Cancelled");
			}
			if (e instanceof ClientSafeException) {
				log.debug("Tool '{}' failed: {}", name, e.getMessage());
				return CallToolResult.error(e.getMessage());
			}
			log.error("Tool '{}' failed with an internal error", name, e);
			return CallToolResult.error("Tool '" + name + "' failed with an internal error");
		}
	}

	private <I, O> CallToolResult call(RegisteredTool<I, O> registered, ObjectNode arguments, ToolContext context) {
		String name = registered.definition().name();
		List<String> violations = JsonSchemas.violations(registered.inputSchema(), arguments);
		if (!violations.isEmpty()) {
			throw new ToolArgumentsException(name, violations);
		}
		ToolResult<O> result = registered.tool().call(bind(name, arguments, registered.tool().inputType()), context);
		JsonNode structured = structured(registered, result);
		List<Content> content = result.content();
		if (content.isEmpty() && structured != null) {
			content = List.of(Content.text(mapper.writeValueAsString(structured)));
		}
		return new CallToolResult(content, structured, false);
	}

	private <I> I bind(String name, ObjectNode arguments, Class<I> type) {
		try {
			return mapper.treeToValue(arguments, type);
		} catch (JacksonException e) {
			// The schema cannot express everything, e.g. the range of an int
			log.debug("Binding arguments of tool '{}' failed: {}", name, e.getClass().getSimpleName());
			throw new ToolArgumentsException(name, List.of("a value has the wrong type or is out of range"));
		}
	}

	private JsonNode structured(RegisteredTool<?, ?> registered, ToolResult<?> result) {
		if (registered.outputSchema() == null) {
			return null;
		}
		JsonNode structured = mapper.valueToTree(result.structured());
		List<String> violations = JsonSchemas.violations(registered.outputSchema(), structured);
		if (!violations.isEmpty()) {
			throw new IllegalStateException(violations.size() + " violation(s) of the output schema");
		}
		return structured;
	}
}
