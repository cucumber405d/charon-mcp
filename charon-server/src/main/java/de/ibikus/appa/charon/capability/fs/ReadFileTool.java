package de.ibikus.appa.charon.capability.fs;

import org.springframework.stereotype.Component;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;

import de.ibikus.appa.charon.api.content.Content;
import de.ibikus.appa.charon.api.tool.McpTool;
import de.ibikus.appa.charon.api.tool.RiskLevel;
import de.ibikus.appa.charon.api.tool.ToolContext;
import de.ibikus.appa.charon.api.tool.ToolDescriptor;
import de.ibikus.appa.charon.api.tool.ToolResult;
import de.ibikus.appa.charon.sandbox.SandboxService;
import jakarta.validation.constraints.NotBlank;

/** {@code fs.read_file}. */
@Component
class ReadFileTool implements McpTool<ReadFileTool.Input, ReadFileTool.Output> {

	record Input(@NotBlank @JsonPropertyDescription("File path relative to the sandbox root, e.g. 'docs/cv.md'") String path) {
	}

	record Output(String path, String text) {
	}

	private final SandboxService sandbox;

	ReadFileTool(SandboxService sandbox) {
		this.sandbox = sandbox;
	}

	@Override
	public ToolDescriptor descriptor() {
		return new ToolDescriptor("fs.read_file", "Read file", "Reads a UTF-8 text file from the sandbox.",
				RiskLevel.READ).requiring(FsScopes.READ);
	}

	@Override
	public Class<Input> inputType() {
		return Input.class;
	}

	@Override
	public Class<Output> outputType() {
		return Output.class;
	}

	@Override
	public ToolResult<Output> call(Input input, ToolContext context) {
		String text = sandbox.readFile(input.path());
		return ToolResult.of(new Output(input.path(), text), Content.text(text));
	}
}
