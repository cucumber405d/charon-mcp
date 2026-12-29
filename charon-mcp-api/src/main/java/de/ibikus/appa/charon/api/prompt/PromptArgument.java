package de.ibikus.appa.charon.api.prompt;

import java.util.Objects;

import com.fasterxml.jackson.annotation.JsonInclude;

/** An argument the client can fill in before it requests a prompt. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record PromptArgument(String name, String description, boolean required) {

	public PromptArgument {
		Objects.requireNonNull(name, "name");
	}
}
