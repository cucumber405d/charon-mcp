package de.ibikus.appa.charon.core.handler;

import java.util.List;

import de.ibikus.appa.charon.api.completion.CompletionProvider;
import de.ibikus.appa.charon.api.completion.CompletionRequest;
import de.ibikus.appa.charon.api.error.McpException;
import de.ibikus.appa.charon.core.prompt.PromptRegistry;
import de.ibikus.appa.charon.core.resource.ResourceRegistry;
import de.ibikus.appa.charon.core.rpc.McpMethodHandler;
import de.ibikus.appa.charon.core.rpc.Params;
import de.ibikus.appa.charon.core.rpc.RequestContext;
import tools.jackson.databind.node.ObjectNode;

/** {@code completion/complete}: asks all providers and returns at most 100 values, as MCP requires. */
public final class CompleteHandler implements McpMethodHandler {

	private static final int MAX_VALUES = 100;

	record Completion(List<String> values, int total, boolean hasMore) {
	}

	record Result(Completion completion) {
	}

	private final List<CompletionProvider> providers;
	private final PromptRegistry prompts;
	private final ResourceRegistry resources;

	public CompleteHandler(List<CompletionProvider> providers, PromptRegistry prompts, ResourceRegistry resources) {
		this.providers = List.copyOf(providers);
		this.prompts = prompts;
		this.resources = resources;
	}

	@Override
	public String method() {
		return "completion/complete";
	}

	@Override
	public Object handle(ObjectNode params, RequestContext context) {
		CompletionRequest.Reference reference = reference(Params.optionalObject(params, "ref"));
		ObjectNode argument = Params.optionalObject(params, "argument");
		String value = Params.optionalString(argument, "value");
		if (value == null) {
			throw McpException.invalidParams("Missing params.argument.value");
		}
		CompletionRequest request = new CompletionRequest(reference, Params.requiredString(argument, "name"), value,
				Params.strings(Params.optionalObject(params, "context"), "arguments"));
		List<String> values = providers.stream().filter(provider -> context.hasScopes(provider.requiredScopes()))
				.flatMap(provider -> provider.complete(request).stream()).distinct().toList();
		return new Result(new Completion(values.stream().limit(MAX_VALUES).toList(), values.size(),
				values.size() > MAX_VALUES));
	}

	private CompletionRequest.Reference reference(ObjectNode ref) {
		String type = Params.requiredString(ref, "type");
		return switch (type) {
		case "ref/prompt" -> {
			String name = Params.requiredString(ref, "name");
			if (prompts.list().stream().noneMatch(prompt -> prompt.name().equals(name))) {
				throw McpException.invalidParams("Unknown prompt: " + name);
			}
			yield new CompletionRequest.Prompt(name);
		}
		case "ref/resource" -> {
			String uri = Params.requiredString(ref, "uri");
			if (resources.templates().stream().noneMatch(template -> template.uriTemplate().equals(uri))) {
				throw McpException.invalidParams("Unknown resource template: " + uri);
			}
			yield new CompletionRequest.ResourceTemplate(uri);
		}
		default -> throw McpException.invalidParams("Unknown reference type: " + type);
		};
	}
}
