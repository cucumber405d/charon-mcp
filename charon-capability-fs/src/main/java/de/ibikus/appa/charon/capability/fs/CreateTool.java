package de.ibikus.appa.charon.capability.fs;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;

import de.ibikus.appa.charon.api.tool.RiskLevel;
import de.ibikus.appa.charon.api.tool.ToolContext;
import de.ibikus.appa.charon.api.tool.ToolDescriptor;
import de.ibikus.appa.charon.api.tool.ToolResult;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/** {@code fs.create}. */
final class CreateTool extends FsTool<CreateTool.Input, Void> {

	record Input(@NotBlank @JsonPropertyDescription(FILE) String path,
			@NotNull @JsonPropertyDescription("Content of the new file") String content) {
	}

	CreateTool(FileStore files) {
		super(files, new ToolDescriptor("fs.create", "Create file",
				"Creates a new UTF-8 text file. Fails if the file already exists.", RiskLevel.WRITE)
				.requiring(FsScopes.WRITE), Input.class, Void.class);
	}

	@Override
	public ToolResult<Void> call(Input input, ToolContext context) {
		files.create(input.path(), input.content());
		return ToolResult.text("Created " + input.path());
	}
}
