package de.ibikus.appa.charon.tools.impl;

import java.util.List;

import org.springframework.stereotype.Component;

import de.ibikus.appa.charon.dto.ListResourcesInput;
import de.ibikus.appa.charon.dto.ResourceDto;
import de.ibikus.appa.charon.service.ResourceService;
import de.ibikus.appa.charon.tools.FileTool;
import de.ibikus.appa.charon.tools.ToolRiskLevel;

@Component
public class ListResourcesTool implements FileTool<ListResourcesInput> {
	private final ResourceService resourceService;

	public ListResourcesTool(ResourceService resourceService) {
		this.resourceService = resourceService;
	}

	@Override
	public String getName() {
		return "fs.list_resources";
	}

	@Override
	public String getDescription() {
		return "Lists resources in the sandbox (wrapper over MCP resources/list).";
	}

	@Override
	public boolean isReadOnly() {
		return true;
	}

	@Override
	public Object execute(ListResourcesInput input) {
		// На старте можно игнорировать path и просто отдавать root (как resources/list
		// сейчас)
		// Если хочешь path-версию — см. блок ниже.
		String path = (input == null || input.getPath() == null || input.getPath().isBlank()) ? "." : input.getPath();
		return resourceService.listResources(path);
	}

	@Override
	public ToolRiskLevel getRiskLevel() {
		return ToolRiskLevel.SAFE;
	}

	@Override
	public Class<ListResourcesInput> getInputType() {
		return ListResourcesInput.class;
	}
}
