package de.ibikus.appa.charon.api.prompt;

import java.util.Objects;

import com.fasterxml.jackson.annotation.JsonProperty;

import de.ibikus.appa.charon.api.content.Content;

/** One message of a rendered prompt. */
public record PromptMessage(Role role, Content content) {

	/** MCP knows only these two roles; there is no system role. */
	public enum Role {
		@JsonProperty("user")
		USER,
		@JsonProperty("assistant")
		ASSISTANT
	}

	public PromptMessage {
		Objects.requireNonNull(role, "role");
		Objects.requireNonNull(content, "content");
	}
}
