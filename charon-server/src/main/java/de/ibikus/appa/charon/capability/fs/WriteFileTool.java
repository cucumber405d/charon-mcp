package de.ibikus.appa.charon.capability.fs;

import org.springframework.stereotype.Component;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;

import de.ibikus.appa.charon.api.tool.McpTool;
import de.ibikus.appa.charon.api.tool.RiskLevel;
import de.ibikus.appa.charon.api.tool.ToolAnnotations;
import de.ibikus.appa.charon.api.tool.ToolContext;
import de.ibikus.appa.charon.api.tool.ToolDescriptor;
import de.ibikus.appa.charon.api.tool.ToolResult;
import de.ibikus.appa.charon.sandbox.SandboxService;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/** {@code fs.write_file}. */
@Component
class WriteFileTool implements McpTool<WriteFileTool.Input, Void> {

	/** The old content is lost, but writing the same content twice changes nothing. */
	private static final ToolAnnotations OVERWRITES = new ToolAnnotations(false, true, true, false);

	record Input(@NotBlank @JsonPropertyDescription("Path of the file relative to the sandbox root") String path,
			@NotNull @JsonPropertyDescription("The complete new content") String content) {
	}

	private final SandboxService sandbox;

	WriteFileTool(SandboxService sandbox) {
		this.sandbox = sandbox;
	}

	@Override
	public ToolDescriptor descriptor() {
		return new ToolDescriptor("fs.write_file", "Write file",
				"Replaces the content of an existing UTF-8 text file in the sandbox.", RiskLevel.WRITE, OVERWRITES)
				.requiring(FsScopes.WRITE);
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
		sandbox.writeFile(input.path(), input.content());
		return ToolResult.text("Wrote " + input.path());
	}
}
