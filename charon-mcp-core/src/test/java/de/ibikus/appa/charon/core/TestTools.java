package de.ibikus.appa.charon.core;

import java.util.List;
import java.util.function.BiFunction;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;

import de.ibikus.appa.charon.api.tool.McpTool;
import de.ibikus.appa.charon.api.tool.RiskLevel;
import de.ibikus.appa.charon.api.tool.ToolContext;
import de.ibikus.appa.charon.api.tool.ToolDescriptor;
import de.ibikus.appa.charon.api.tool.ToolResult;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

/** Tools for the engine tests. */
public final class TestTools {

	public record Input(@NotBlank @JsonPropertyDescription("Text to repeat") String text,
			@Min(1) @Max(5) Integer times) {
	}

	public record Output(String text, int length, List<String> parts) {
	}

	private TestTools() {
	}

	public static McpTool<Input, Output> tool(String name, BiFunction<Input, ToolContext, ToolResult<Output>> body) {
		return create(name, Input.class, Output.class, body);
	}

	public static <I, O> McpTool<I, O> create(String name, Class<I> input, Class<O> output,
			BiFunction<I, ToolContext, ToolResult<O>> body) {
		return new McpTool<>() {
			@Override
			public ToolDescriptor descriptor() {
				return new ToolDescriptor(name, "Title of " + name, "Description of " + name, RiskLevel.READ);
			}

			@Override
			public Class<I> inputType() {
				return input;
			}

			@Override
			public Class<O> outputType() {
				return output;
			}

			@Override
			public ToolResult<O> call(I value, ToolContext context) {
				return body.apply(value, context);
			}
		};
	}
}
