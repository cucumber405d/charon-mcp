package de.ibikus.appa.charon.capability.fs;

import java.util.List;

import org.springframework.stereotype.Component;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;

import de.ibikus.appa.charon.api.tool.McpTool;
import de.ibikus.appa.charon.api.tool.RiskLevel;
import de.ibikus.appa.charon.api.tool.ToolContext;
import de.ibikus.appa.charon.api.tool.ToolDescriptor;
import de.ibikus.appa.charon.api.tool.ToolResult;
import de.ibikus.appa.charon.sandbox.SandboxService;
import jakarta.validation.constraints.NotBlank;

/** {@code fs.list_files}. */
@Component
class ListFilesTool implements McpTool<ListFilesTool.Input, ListFilesTool.Output> {

	record Input(
			@NotBlank @JsonPropertyDescription("Directory relative to the sandbox root, e.g. '.' or 'docs/cv'") String path) {
	}

	record Entry(String path, String name, long size, boolean directory, String uri, String mimeType) {
	}

	record Output(List<Entry> files) {
	}

	private final SandboxService sandbox;

	ListFilesTool(SandboxService sandbox) {
		this.sandbox = sandbox;
	}

	@Override
	public ToolDescriptor descriptor() {
		return new ToolDescriptor("fs.list_files", "List files",
				"Lists the files and directories in one directory of the sandbox.", RiskLevel.READ).requiring(FsScopes.READ);
	}

	@Override
	public Class<Input> inputType() {
		return Input.class;
	}

	@Override
	public Class<Output> outputType() {
		return Output.class;
	}

	@Override
	public ToolResult<Output> call(Input input, ToolContext context) {
		return ToolResult.of(new Output(sandbox.listFiles(input.path()).stream()
				.map(file -> new Entry(file.getPath(), file.getName(), file.getSize(), file.isDirectory(),
						FsUris.toUri(file.getPath()), file.getMimeType()))
				.toList()));
	}
}
