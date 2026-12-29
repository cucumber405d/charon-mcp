package de.ibikus.appa.charon.api.completion;

import java.util.Map;

/**
 * @param reference what is being filled in; it exists
 * @param argument  name of the argument
 * @param value     what the user has typed so far
 * @param context   values of arguments that are already filled in
 */
public record CompletionRequest(Reference reference, String argument, String value, Map<String, String> context) {

	public sealed interface Reference {
	}

	public record Prompt(String name) implements Reference {
	}

	public record ResourceTemplate(String uriTemplate) implements Reference {
	}

	public CompletionRequest {
		context = Map.copyOf(context);
	}
}
