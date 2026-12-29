package de.ibikus.appa.charon.capability.fs;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;

import de.ibikus.appa.charon.api.tool.RiskLevel;
import de.ibikus.appa.charon.api.tool.ToolContext;
import de.ibikus.appa.charon.api.tool.ToolDescriptor;
import de.ibikus.appa.charon.api.tool.ToolResult;
import jakarta.validation.constraints.NotBlank;

/** {@code fs.list}. */
final class ListTool extends FsTool<ListTool.Input, ListTool.Output> {

	record Input(@NotBlank @JsonPropertyDescription(DIRECTORY) String path) {
	}

	record Output(List<FileView> files) {
	}

	ListTool(FileStore files) {
		super(files, new ToolDescriptor("fs.list", "List files",
				"Lists the files and directories in one directory. Start with '.' to see the roots.", RiskLevel.READ)
				.requiring(FsScopes.READ), Input.class, Output.class);
	}

	@Override
	public ToolResult<Output> call(Input input, ToolContext context) {
		return ToolResult.of(new Output(files.list(input.path()).stream().map(FileView::of).toList()));
	}
}
