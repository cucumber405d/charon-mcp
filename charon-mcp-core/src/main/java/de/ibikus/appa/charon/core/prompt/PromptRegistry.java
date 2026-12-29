package de.ibikus.appa.charon.core.prompt;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import de.ibikus.appa.charon.api.caller.Caller;
import de.ibikus.appa.charon.api.error.McpException;
import de.ibikus.appa.charon.api.prompt.PromptDescriptor;
import de.ibikus.appa.charon.api.prompt.PromptProvider;
import de.ibikus.appa.charon.api.prompt.PromptResult;

/** All prompt providers of the server. If two providers have a prompt with the same name, the first one wins. */
public final class PromptRegistry {

	private final List<PromptProvider> providers;

	public PromptRegistry(List<PromptProvider> providers) {
		this.providers = List.copyOf(providers);
	}

	/** Registers a listener for changes of the prompt list. */
	public void onChange(Runnable listener) {
		providers.forEach(provider -> provider.onChange(listener));
	}

	public boolean isEmpty() {
		return providers.isEmpty();
	}

	public List<PromptDescriptor> list() {
		Map<String, PromptDescriptor> byName = new LinkedHashMap<>();
		for (PromptProvider provider : providers) {
			provider.list().forEach(prompt -> byName.putIfAbsent(prompt.name(), prompt));
		}
		return List.copyOf(byName.values());
	}

	/** @throws McpException invalid params if no provider has the prompt */
	public PromptResult get(String name, Map<String, String> arguments, Caller caller) {
		return providers.stream().map(provider -> provider.get(name, arguments, caller)).flatMap(Optional::stream)
				.findFirst().orElseThrow(() -> McpException.invalidParams("Unknown prompt: " + name));
	}
}
