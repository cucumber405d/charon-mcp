package de.ibikus.appa.charon.capability.fs;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;

import de.ibikus.appa.charon.api.tool.RiskLevel;
import de.ibikus.appa.charon.api.tool.ToolContext;
import de.ibikus.appa.charon.api.tool.ToolDescriptor;
import de.ibikus.appa.charon.api.tool.ToolResult;
import jakarta.validation.constraints.NotBlank;

/** {@code fs.stat}. */
final class StatTool extends FsTool<StatTool.Input, FileView> {

	record Input(@NotBlank @JsonPropertyDescription("Path of a file or directory, starting with the name of a root") String path) {
	}

	StatTool(FileStore files) {
		super(files, new ToolDescriptor("fs.stat", "File details",
				"Tells type, size and time of the last change of a file or directory, without reading it.",
				RiskLevel.READ).requiring(FsScopes.READ), Input.class, FileView.class);
	}

	@Override
	public ToolResult<FileView> call(Input input, ToolContext context) {
		return ToolResult.of(FileView.of(files.stat(input.path())));
	}
}
