package de.ibikus.appa.charon.api.prompt;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;

/** A rendered prompt. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record PromptResult(String description, List<PromptMessage> messages) {

	public PromptResult {
		messages = List.copyOf(messages);
	}
}
