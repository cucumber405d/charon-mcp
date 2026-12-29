package de.ibikus.appa.charon.capability.fs;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;

import de.ibikus.appa.charon.api.tool.RiskLevel;
import de.ibikus.appa.charon.api.tool.ToolContext;
import de.ibikus.appa.charon.api.tool.ToolDescriptor;
import de.ibikus.appa.charon.api.tool.ToolResult;
import jakarta.validation.constraints.NotBlank;

/** {@code fs.move}. */
final class MoveTool extends FsTool<MoveTool.Input, Void> {

	record Input(@NotBlank @JsonPropertyDescription(FILE) String from,
			@NotBlank @JsonPropertyDescription("New path of the file; its directory must exist") String to) {
	}

	MoveTool(FileStore files) {
		super(files, new ToolDescriptor("fs.move", "Move file",
				"Moves or renames a file, also into another root. Fails if the target exists.", RiskLevel.WRITE)
				.requiring(FsScopes.WRITE), Input.class, Void.class);
	}

	@Override
	public ToolResult<Void> call(Input input, ToolContext context) {
		files.move(input.from(), input.to());
		return ToolResult.text("Moved " + input.from() + " to " + input.to());
	}
}
