package de.ibikus.mcpserver.service;

import org.springframework.stereotype.Service;

import de.ibikus.mcpserver.dto.CapabilityDto;
import de.ibikus.mcpserver.dto.ResourceDto;
import de.ibikus.mcpserver.dto.SchemaDto;
import de.ibikus.mcpserver.dto.ToolDto;

import java.util.List;

@Service
public class CapabilityService {

	private final ToolService toolService;
	private final ResourceService resourceService;
	private final SchemaService schemaService;

	public CapabilityService(ToolService toolService, ResourceService resourceService, SchemaService schemaService) {
		this.toolService = toolService;
		this.resourceService = resourceService;
		this.schemaService = schemaService;
	}

	public CapabilityDto getCapabilities() {
		CapabilityDto capabilityDto = new CapabilityDto();
		List<ToolDto> tools = toolService.getTools();
		List<ResourceDto> resources = resourceService.listResources(".");
		List<SchemaDto> schemas = schemaService.getSchemas();

		capabilityDto.setTools(tools);
		capabilityDto.setResources(resources);
		capabilityDto.setSchemas(schemas);

		return capabilityDto;
	}
}
