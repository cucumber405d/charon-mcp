package de.ibikus.mcpserver.service;

import de.ibikus.mcpserver.dto.SchemaDto;
import org.springframework.stereotype.Service;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

@Service
public class ToolSchemaService {

	private static final List<String> TOOLS = Arrays.asList("ping", "ping-pong", "fs.list_resources", "fs.list_files", "fs.read_file", "fs.write_file",
			"fs.create_file", "fs.delete_file");

	private final SchemaLoader schemaLoader;

	public ToolSchemaService(SchemaLoader schemaLoader) {
		this.schemaLoader = schemaLoader;
	}

	public JsonNode getInputSchemaOrThrow(String toolName) {
		if (!TOOLS.contains(toolName)) {
			throw new IllegalArgumentException("No schema registered for tool: " + toolName);
		}

		String schemaPath = "mcp/schemas/" + toolName + ".input.schema.json";
		return schemaLoader.loadSchema(schemaPath);
	}

	public List<SchemaDto> getSchemas() {
		List<SchemaDto> schemas = new ArrayList<>();
		for (String tool : TOOLS) {
			String schemaPath = "mcp/schemas/" + tool + ".input.schema.json";
			JsonNode inputSchema;
			try {
				inputSchema = schemaLoader.loadSchema(schemaPath);
			} catch (IllegalStateException e) {
				throw new IllegalStateException(
						"Fehler beim Laden des Schemas für Tool '" + tool + "': " + e.getMessage(), e);
			}
			schemas.add(new SchemaDto(tool, inputSchema, null));
		}
		return schemas;
	}
}
