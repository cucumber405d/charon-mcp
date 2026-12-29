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

/** {@code fs.delete_file}. */
@Component
class DeleteFileTool implements McpTool<DeleteFileTool.Input, Void> {

	record Input(@NotBlank @JsonPropertyDescription("Path of the file relative to the sandbox root") String path) {
	}

	private final SandboxService sandbox;

	DeleteFileTool(SandboxService sandbox) {
		this.sandbox = sandbox;
	}

	@Override
	public ToolDescriptor descriptor() {
		return new ToolDescriptor("fs.delete_file", "Delete file", "Deletes a file in the sandbox.",
				RiskLevel.DESTRUCTIVE).requiring(FsScopes.WRITE);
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
		sandbox.deleteFile(input.path());
		return ToolResult.text("Deleted " + input.path());
	}
}
