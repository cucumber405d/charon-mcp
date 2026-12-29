package de.ibikus.appa.charon.api.tool;

import java.util.List;
import java.util.Objects;

import de.ibikus.appa.charon.api.content.Content;

/**
 * The result of a successful call. Failures are exceptions, see {@link McpTool#call}.
 *
 * @param structured value of the output type; {@code null} only for tools without structured output
 * @param content    content blocks; if empty, the engine adds the structured value as JSON text
 */
public record ToolResult<O>(O structured, List<Content> content) {

	public ToolResult {
		content = List.copyOf(content);
	}

	public static <O> ToolResult<O> of(O structured, Content... content) {
		return new ToolResult<>(Objects.requireNonNull(structured, "structured"), List.of(content));
	}

	public static ToolResult<Void> text(String text) {
		return new ToolResult<>(null, List.of(Content.text(text)));
	}
}
