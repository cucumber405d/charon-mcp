package de.ibikus.appa.charon.core.handler;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonInclude;

import de.ibikus.appa.charon.core.prompt.PromptRegistry;
import de.ibikus.appa.charon.core.resource.ResourceRegistry;
import de.ibikus.appa.charon.core.rpc.McpMethodHandler;
import de.ibikus.appa.charon.core.rpc.Params;
import de.ibikus.appa.charon.core.rpc.RequestContext;
import tools.jackson.databind.node.ObjectNode;

/**
 * {@code initialize}: negotiates the revision and announces the server and the capabilities that have
 * providers. A client that asks for an unsupported revision gets the latest one and decides itself whether to
 * go on. The transport creates the session.
 */
public final class InitializeHandler implements McpMethodHandler {

	public static final String METHOD = "initialize";

	/**
	 * Latest first. 2025-06-18 differs from 2025-11-25 only by optional features this server does not use;
	 * older revisions require JSON-RPC batches.
	 */
	public static final List<String> SUPPORTED_VERSIONS = List.of("2025-11-25", "2025-06-18");

	public record ServerInfo(String name, String title, String version) {
	}

	@JsonInclude(JsonInclude.Include.NON_NULL)
	record Result(String protocolVersion, Map<String, Object> capabilities, ServerInfo serverInfo,
			String instructions) {
	}

	private final ServerInfo serverInfo;
	private final String instructions;
	private final Map<String, Object> capabilities = new LinkedHashMap<>();

	/**
	 * @param instructions hints for the model on how to use the server, {@code null} if there are none
	 * @param completions  whether there are completion providers
	 */
	public InitializeHandler(ServerInfo serverInfo, String instructions, ResourceRegistry resources,
			PromptRegistry prompts, boolean completions) {
		this.serverInfo = serverInfo;
		this.instructions = instructions;
		capabilities.put("logging", Map.of());
		capabilities.put("tools", Map.of());
		if (!resources.isEmpty()) {
			capabilities.put("resources",
					resources.reportsChanges() ? Map.of("subscribe", true, "listChanged", true) : Map.of());
		}
		if (!prompts.isEmpty()) {
			capabilities.put("prompts", Map.of("listChanged", true));
		}
		if (completions) {
			capabilities.put("completions", Map.of());
		}
	}

	@Override
	public String method() {
		return METHOD;
	}

	@Override
	public Object handle(ObjectNode params, RequestContext context) {
		String requested = Params.requiredString(params, "protocolVersion");
		String version = SUPPORTED_VERSIONS.contains(requested) ? requested : SUPPORTED_VERSIONS.getFirst();
		return new Result(version, capabilities, serverInfo, instructions);
	}
}
