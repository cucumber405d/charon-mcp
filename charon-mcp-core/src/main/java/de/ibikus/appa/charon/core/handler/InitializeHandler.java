package de.ibikus.appa.charon.core.handler;

import java.util.LinkedHashMap;
import java.util.Map;

import de.ibikus.appa.charon.core.prompt.PromptRegistry;
import de.ibikus.appa.charon.core.resource.ResourceRegistry;
import de.ibikus.appa.charon.core.rpc.McpMethodHandler;
import de.ibikus.appa.charon.core.rpc.RequestContext;
import tools.jackson.databind.node.ObjectNode;

/**
 * {@code initialize}: announces the revision, the server and the capabilities that have providers. The answer
 * always names the only supported revision; a client that does not know it disconnects, as MCP prescribes.
 */
public final class InitializeHandler implements McpMethodHandler {

	public static final String PROTOCOL_VERSION = "2025-11-25";

	public record ServerInfo(String name, String title, String version) {
	}

	record Result(String protocolVersion, Map<String, Object> capabilities, ServerInfo serverInfo) {
	}

	private final Result result;

	public InitializeHandler(ServerInfo serverInfo, ResourceRegistry resources, PromptRegistry prompts) {
		Map<String, Object> capabilities = new LinkedHashMap<>();
		capabilities.put("tools", Map.of());
		if (!resources.isEmpty()) {
			capabilities.put("resources", Map.of());
		}
		if (!prompts.isEmpty()) {
			capabilities.put("prompts", Map.of());
		}
		this.result = new Result(PROTOCOL_VERSION, capabilities, serverInfo);
	}

	@Override
	public String method() {
		return "initialize";
	}

	@Override
	public Object handle(ObjectNode params, RequestContext context) {
		return result;
	}
}
