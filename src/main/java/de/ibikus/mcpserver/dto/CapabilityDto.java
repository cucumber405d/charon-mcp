package de.ibikus.mcpserver.dto;

import java.util.List;

public class CapabilityDto {
	private List<ToolDto> tools;
	private List<ResourceDto> resources;
	private List<SchemaDto> schemas;

	public CapabilityDto() {
		// No-Args-Konstruktor
	}

	public List<ToolDto> getTools() {
		return tools;
	}

	public void setTools(List<ToolDto> tools) {
		this.tools = tools;
	}

	public List<ResourceDto> getResources() {
		return resources;
	}

	public void setResources(List<ResourceDto> resources) {
		this.resources = resources;
	}

	public List<SchemaDto> getSchemas() {
		return schemas;
	}

	public void setSchemas(List<SchemaDto> schemas) {
		this.schemas = schemas;
	}
}
