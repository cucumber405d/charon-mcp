package de.ibikus.appa.charon.core.tool;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

import de.ibikus.appa.charon.api.content.Content;
import tools.jackson.databind.JsonNode;

/** The result of {@code tools/call} in the wire format of MCP. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record CallToolResult(List<Content> content, JsonNode structuredContent,
		@JsonProperty("isError") boolean isError) implements ToolOutcome {

	/** The tool has failed or was not run; the message is for the model. */
	public static CallToolResult error(String message) {
		return new CallToolResult(List.of(Content.text(message)), null, true);
	}
}
