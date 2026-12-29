package de.ibikus.mcpserver.service;

import de.ibikus.mcpserver.dto.SchemaDto;
import org.springframework.stereotype.Service;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

@Service
public class ResourceSchemaService {

	private static final List<String> RESOURCE_TYPES = Arrays.asList("resource.file", "resource.directory");

	private final SchemaLoader schemaLoader;
	
	public ResourceSchemaService(SchemaLoader schemaLoader) {
		this.schemaLoader = schemaLoader;
	}

	public List<SchemaDto> getSchemas() {
		List<SchemaDto> schemas = new ArrayList<>();
		for (String type : RESOURCE_TYPES) {
			String shortType = type.substring(type.indexOf('.') + 1); // "file" oder "directory"
			String schemaPath = "mcp/schemas/resources/" + shortType + ".descriptor.schema.json";
			JsonNode inputSchema;
			try {
				inputSchema = schemaLoader.loadSchema(schemaPath);
			} catch (IllegalStateException e) {
				throw new IllegalStateException(
						"Fehler beim Laden des Schemas für Resource-Typ '" + type + "': " + e.getMessage(), e);
			}
			schemas.add(new SchemaDto(type, inputSchema, null));
		}
		return schemas;
	}
}
