package de.ibikus.appa.charon.capability.fs;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;

import de.ibikus.appa.charon.api.content.Content;
import de.ibikus.appa.charon.api.tool.RiskLevel;
import de.ibikus.appa.charon.api.tool.ToolContext;
import de.ibikus.appa.charon.api.tool.ToolDescriptor;
import de.ibikus.appa.charon.api.tool.ToolResult;
import jakarta.validation.constraints.NotBlank;

/** {@code fs.read}. */
final class ReadTool extends FsTool<ReadTool.Input, ReadTool.Output> {

	record Input(@NotBlank @JsonPropertyDescription(FILE) String path) {
	}

	record Output(String path, String text) {
	}

	ReadTool(FileStore files) {
		super(files, new ToolDescriptor("fs.read", "Read file",
				"Reads a UTF-8 text file. Binary files are available as resources, see the uri in fs.list.",
				RiskLevel.READ).requiring(FsScopes.READ), Input.class, Output.class);
	}

	@Override
	public ToolResult<Output> call(Input input, ToolContext context) {
		String text = files.readText(input.path());
		return ToolResult.of(new Output(input.path(), text), Content.text(text));
	}
}
