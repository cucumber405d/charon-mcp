package de.ibikus.appa.charon.core.handler;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

import de.ibikus.appa.charon.api.caller.Caller;
import de.ibikus.appa.charon.api.prompt.PromptDescriptor;
import de.ibikus.appa.charon.api.resource.ResourceDescriptor;
import de.ibikus.appa.charon.api.resource.ResourceTemplate;
import de.ibikus.appa.charon.core.page.Paginator;
import de.ibikus.appa.charon.core.prompt.PromptRegistry;
import de.ibikus.appa.charon.core.resource.ResourceRegistry;
import de.ibikus.appa.charon.core.rpc.McpMethodHandler;
import de.ibikus.appa.charon.core.rpc.Params;
import de.ibikus.appa.charon.core.rpc.RequestContext;
import de.ibikus.appa.charon.core.tool.ToolDefinition;
import de.ibikus.appa.charon.core.tool.ToolRegistry;
import tools.jackson.databind.node.ObjectNode;

/** The paginated list methods; they differ only in the source of the items. */
public final class ListHandler<T> implements McpMethodHandler {

	private final String method;
	private final String property;
	private final Function<Caller, List<T>> items;
	private final Function<T, String> key;
	private final Paginator paginator;
	private final Duration cacheTtl;

	private ListHandler(String method, String property, Function<Caller, List<T>> items, Function<T, String> key,
			Paginator paginator, Duration cacheTtl) {
		this.method = method;
		this.property = property;
		this.items = items;
		this.key = key;
		this.paginator = paginator;
		this.cacheTtl = cacheTtl;
	}

	public static McpMethodHandler tools(ToolRegistry registry, Paginator paginator) {
		return new ListHandler<>("tools/list", "tools", caller -> registry.definitions(), ToolDefinition::name, paginator,
				FIXED_UNTIL_RESTART);
	}

	public static McpMethodHandler resources(ResourceRegistry registry, Paginator paginator) {
		return new ListHandler<>("resources/list", "resources", registry::list, ResourceDescriptor::uri, paginator,
				Duration.ZERO);
	}

	public static McpMethodHandler resourceTemplates(ResourceRegistry registry, Paginator paginator) {
		return new ListHandler<>("resources/templates/list", "resourceTemplates", caller -> registry.templates(),
				ResourceTemplate::uriTemplate, paginator, FIXED_UNTIL_RESTART);
	}

	public static McpMethodHandler prompts(PromptRegistry registry, Paginator paginator) {
		return new ListHandler<>("prompts/list", "prompts", caller -> registry.list(), PromptDescriptor::name, paginator,
				Duration.ZERO);
	}

	@Override
	public String method() {
		return method;
	}

	@Override
	public Optional<Duration> cacheTtl() {
		return Optional.of(cacheTtl);
	}

	@Override
	public Object handle(ObjectNode params, RequestContext context) {
		Paginator.Page<T> page = paginator.page(items.apply(context), key, Params.optionalString(params, "cursor"));
		Map<String, Object> result = new LinkedHashMap<>();
		result.put(property, page.items());
		if (page.nextCursor() != null) {
			result.put("nextCursor", page.nextCursor());
		}
		return result;
	}
}
