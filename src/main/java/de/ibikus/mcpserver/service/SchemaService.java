package de.ibikus.mcpserver.service;

import org.springframework.stereotype.Service;
import de.ibikus.mcpserver.dto.SchemaDto;

import java.util.ArrayList;
import java.util.List;

@Service
public class SchemaService {

	private final ToolSchemaService toolSchemaService;
	private final ResourceSchemaService resourceSchemaService;

	public SchemaService(ToolSchemaService toolSchemaService, ResourceSchemaService resourceSchemaService) {
		this.toolSchemaService = toolSchemaService;
		this.resourceSchemaService = resourceSchemaService;
	}

	public List<SchemaDto> getSchemas() {
		List<SchemaDto> allSchemas = new ArrayList<>();
		allSchemas.addAll(toolSchemaService.getSchemas());
		allSchemas.addAll(resourceSchemaService.getSchemas());
		return allSchemas;
	}
}
