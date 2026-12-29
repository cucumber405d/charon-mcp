package de.ibikus.appa.charon.capability.fs;

import org.springframework.stereotype.Component;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;

import de.ibikus.appa.charon.api.tool.McpTool;
import de.ibikus.appa.charon.api.tool.RiskLevel;
import de.ibikus.appa.charon.api.tool.ToolContext;
import de.ibikus.appa.charon.api.tool.ToolDescriptor;
import de.ibikus.appa.charon.api.tool.ToolResult;
import de.ibikus.appa.charon.sandbox.SandboxService;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/** {@code fs.create_file}. */
@Component
class CreateFileTool implements McpTool<CreateFileTool.Input, Void> {

	record Input(@NotBlank @JsonPropertyDescription("Path of the new file relative to the sandbox root") String path,
			@NotNull @JsonPropertyDescription("Initial content") String content) {
	}

	private final SandboxService sandbox;

	CreateFileTool(SandboxService sandbox) {
		this.sandbox = sandbox;
	}

	@Override
	public ToolDescriptor descriptor() {
		return new ToolDescriptor("fs.create_file", "Create file",
				"Creates a new UTF-8 text file in the sandbox. Fails if the file already exists.", RiskLevel.WRITE).requiring(FsScopes.WRITE);
	}

	@Override
	public Class<Input> inputType() {
		return Input.class;
	}

	@Override
	public Class<Void> outputType() {
		return Void.class;
	}

	@Override
	public ToolResult<Void> call(Input input, ToolContext context) {
		sandbox.createFile(input.path(), input.content());
		return ToolResult.text("Created " + input.path());
	}
}
