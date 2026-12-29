package de.ibikus.appa.charon.service;

import org.springframework.stereotype.Service;

import tools.jackson.databind.JsonNode;

import java.util.Arrays;
import java.util.List;

@Service
public class ToolSchemaService {

	private static final List<String> TOOLS = Arrays.asList("ping", "fs.list_resources", "fs.list_files", "fs.read_file", "fs.write_file",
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
}
