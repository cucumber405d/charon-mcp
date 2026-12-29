package de.ibikus.appa.charon.api.prompt;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import de.ibikus.appa.charon.api.caller.Caller;

/** A source of prompts. The set of prompts may change while the server runs. */
public interface PromptProvider {

	List<PromptDescriptor> list();

	/**
	 * Renders a prompt.
	 *
	 * @param arguments values by argument name; MCP transmits them as strings
	 * @param caller    who gets the prompt; it must not contain data this caller may not read
	 * @return empty if this provider has no prompt with that name
	 */
	Optional<PromptResult> get(String name, Map<String, String> arguments, Caller caller);

	/**
	 * Registers a listener that the provider calls after its list of prompts has changed. Providers with a fixed
	 * list ignore it.
	 */
	default void onChange(Runnable listener) {
	}
}
