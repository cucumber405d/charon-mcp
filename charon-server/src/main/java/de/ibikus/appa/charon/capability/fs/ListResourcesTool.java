package de.ibikus.appa.charon.capability.fs;

import java.util.List;

import org.springframework.stereotype.Component;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;

import de.ibikus.appa.charon.api.resource.ResourceDescriptor;
import de.ibikus.appa.charon.api.tool.McpTool;
import de.ibikus.appa.charon.api.tool.RiskLevel;
import de.ibikus.appa.charon.api.tool.ToolContext;
import de.ibikus.appa.charon.api.tool.ToolDescriptor;
import de.ibikus.appa.charon.api.tool.ToolResult;
import jakarta.validation.constraints.NotBlank;

/** {@code fs.list_resources}: resources of any directory, while {@code resources/list} shows only the root. */
@Component
class ListResourcesTool implements McpTool<ListResourcesTool.Input, ListResourcesTool.Output> {

	record Input(
			@NotBlank @JsonPropertyDescription("Directory relative to the sandbox root, e.g. '.' or 'docs/cv'") String path) {
	}

	record Output(List<ResourceDescriptor> resources) {
	}

	private final FsResourceProvider provider;

	ListResourcesTool(FsResourceProvider provider) {
		this.provider = provider;
	}

	@Override
	public ToolDescriptor descriptor() {
		return new ToolDescriptor("fs.list_resources", "List resources",
				"Lists the entries of one sandbox directory as MCP resources with their URIs.", RiskLevel.READ).requiring(FsScopes.READ);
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
		return ToolResult.of(new Output(provider.list(input.path())));
	}
}
