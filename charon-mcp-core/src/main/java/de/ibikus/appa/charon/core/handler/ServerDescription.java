package de.ibikus.appa.charon.core.handler;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import de.ibikus.appa.charon.core.prompt.PromptRegistry;
import de.ibikus.appa.charon.core.resource.ResourceRegistry;
import de.ibikus.appa.charon.core.rpc.ServerInfo;

/**
 * What a client learns about the server before it uses it; the same in all revisions.
 *
 * @param instructions hints for the model on how to use the server, {@code null} if there are none
 * @param capabilities only those that have providers
 */
public record ServerDescription(ServerInfo info, String instructions, Map<String, Object> capabilities) {

	/** @param completions whether there are completion providers */
	public static ServerDescription of(ServerInfo info, String instructions, ResourceRegistry resources,
			PromptRegistry prompts, boolean completions) {
		Map<String, Object> capabilities = new LinkedHashMap<>();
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
		return new ServerDescription(info, instructions, Collections.unmodifiableMap(capabilities));
	}
}
