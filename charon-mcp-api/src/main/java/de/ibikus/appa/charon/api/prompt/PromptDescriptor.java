package de.ibikus.appa.charon.api.prompt;

import java.util.List;
import java.util.Objects;

import com.fasterxml.jackson.annotation.JsonInclude;

/** An entry of {@code prompts/list}. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record PromptDescriptor(String name, String title, String description, List<PromptArgument> arguments) {

	public PromptDescriptor {
		Objects.requireNonNull(name, "name");
		arguments = List.copyOf(arguments);
	}
}
