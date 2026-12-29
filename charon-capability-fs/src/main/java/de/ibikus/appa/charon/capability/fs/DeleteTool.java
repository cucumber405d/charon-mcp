package de.ibikus.appa.charon.capability.fs;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;

import de.ibikus.appa.charon.api.tool.RiskLevel;
import de.ibikus.appa.charon.api.tool.ToolContext;
import de.ibikus.appa.charon.api.tool.ToolDescriptor;
import de.ibikus.appa.charon.api.tool.ToolResult;
import jakarta.validation.constraints.NotBlank;

/** {@code fs.delete}. */
final class DeleteTool extends FsTool<DeleteTool.Input, Void> {

	record Input(@NotBlank @JsonPropertyDescription(FILE) String path) {
	}

	DeleteTool(FileStore files) {
		super(files, new ToolDescriptor("fs.delete", "Delete file", "Deletes a file.", RiskLevel.DESTRUCTIVE)
				.requiring(FsScopes.WRITE), Input.class, Void.class);
	}

	@Override
	public ToolResult<Void> call(Input input, ToolContext context) {
		files.delete(input.path());
		return ToolResult.text("Deleted " + input.path());
	}
}
