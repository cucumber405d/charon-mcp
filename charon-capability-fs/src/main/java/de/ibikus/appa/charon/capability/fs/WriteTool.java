package de.ibikus.appa.charon.capability.fs;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;

import de.ibikus.appa.charon.api.tool.RiskLevel;
import de.ibikus.appa.charon.api.tool.ToolAnnotations;
import de.ibikus.appa.charon.api.tool.ToolContext;
import de.ibikus.appa.charon.api.tool.ToolDescriptor;
import de.ibikus.appa.charon.api.tool.ToolResult;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/** {@code fs.write}. */
final class WriteTool extends FsTool<WriteTool.Input, Void> {

	/** The old content is lost, but writing the same content twice changes nothing. */
	private static final ToolAnnotations OVERWRITES = new ToolAnnotations(false, true, true, false);

	record Input(@NotBlank @JsonPropertyDescription(FILE) String path,
			@NotNull @JsonPropertyDescription("The complete new content") String content) {
	}

	WriteTool(FileStore files) {
		super(files, new ToolDescriptor("fs.write", "Write file", "Replaces the content of an existing UTF-8 text file.",
				RiskLevel.WRITE, OVERWRITES).requiring(FsScopes.WRITE), Input.class, Void.class);
	}

	@Override
	public ToolResult<Void> call(Input input, ToolContext context) {
		files.write(input.path(), input.content());
		return ToolResult.text("Wrote " + input.path());
	}
}
