package de.ibikus.appa.charon.core.tool;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import de.ibikus.appa.charon.api.error.McpException;
import de.ibikus.appa.charon.api.tool.McpTool;
import de.ibikus.appa.charon.api.tool.ToolDescriptor;
import de.ibikus.appa.charon.core.schema.JsonSchemaGenerator;
import de.ibikus.appa.charon.core.schema.JsonSchemas;
import tools.jackson.databind.node.ObjectNode;

/** All tools of the server, sorted by name. Tools denied by the policy are neither listed nor callable. */
public final class ToolRegistry {

	private static final Logger log = LoggerFactory.getLogger(ToolRegistry.class);
	private static final Pattern NAME = Pattern.compile("[A-Za-z0-9_.-]{1,128}");

	private final Map<String, RegisteredTool<?, ?>> tools = new TreeMap<>();
	private final Predicate<String> policy;

	/** @param policy decides by name whether a tool is available */
	public ToolRegistry(List<? extends McpTool<?, ?>> tools, Predicate<String> policy, JsonSchemaGenerator schemas) {
		this.policy = policy;
		for (McpTool<?, ?> tool : tools) {
			RegisteredTool<?, ?> registered = register(tool, schemas);
			String name = registered.definition().name();
			if (!NAME.matcher(name).matches()) {
				throw new IllegalStateException("Invalid tool name: " + name);
			}
			if (this.tools.putIfAbsent(name, registered) != null) {
				throw new IllegalStateException("Duplicate tool name detected: " + name);
			}
		}
		log.info("Registered tools: {}", this.tools.keySet());
		log.info("Allowed tools: {}", definitions().stream().map(ToolDefinition::name).toList());
	}

	/** Definitions of the available tools. */
	public List<ToolDefinition> definitions() {
		return tools.values().stream().<ToolDefinition>map(RegisteredTool::definition)
				.filter(definition -> policy.test(definition.name())).toList();
	}

	/** The scopes the available tools require. */
	public Set<String> scopes() {
		return tools.values().stream().filter(tool -> policy.test(tool.definition().name()))
				.flatMap(tool -> tool.descriptor().requiredScopes().stream()).collect(Collectors.toUnmodifiableSet());
	}

	/** @throws McpException invalid params if the tool is unknown or denied */
	RegisteredTool<?, ?> require(String name) {
		RegisteredTool<?, ?> tool = tools.get(name);
		if (tool == null) {
			throw McpException.invalidParams("Unknown tool: " + name);
		}
		if (!policy.test(name)) {
			throw McpException.invalidParams("Tool '" + name + "' is denied by policy.");
		}
		return tool;
	}

	/** Whether the arguments fit the schema of a known tool; if not, the call will fail without running the tool. */
	public boolean accepts(String name, ObjectNode arguments) {
		return JsonSchemas.violations(require(name).inputSchema(), arguments).isEmpty();
	}

	private static <I, O> RegisteredTool<I, O> register(McpTool<I, O> tool, JsonSchemaGenerator schemas) {
		ToolDescriptor descriptor = tool.descriptor();
		ObjectNode input = schemas.inputSchema(tool.inputType());
		ObjectNode output = tool.outputType() == Void.class ? null : schemas.outputSchema(tool.outputType());
		ToolDefinition definition = new ToolDefinition(descriptor.name(), descriptor.title(), descriptor.description(),
				input, output, descriptor.annotations());
		return new RegisteredTool<>(tool, descriptor, definition, JsonSchemas.compile(input),
				output == null ? null : JsonSchemas.compile(output));
	}
}
