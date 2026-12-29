package de.ibikus.appa.charon.service;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Component;

import com.networknt.schema.Schema;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Validates tool arguments against the tool's input JSON Schema before the tool runs.
 * Compiled schemas are cached per tool.
 */
@Component
public class ToolArgumentsValidator {

	private final ToolSchemaService toolSchemaService;
	private final ObjectMapper objectMapper;
	private final Map<String, Schema> cache = new ConcurrentHashMap<>();

	public ToolArgumentsValidator(ToolSchemaService toolSchemaService, ObjectMapper objectMapper) {
		this.toolSchemaService = toolSchemaService;
		this.objectMapper = objectMapper;
	}

	/** @throws ToolArgumentsException if the arguments do not match the schema */
	public void validate(String toolName, Map<String, Object> arguments) {
		Schema schema = cache.computeIfAbsent(toolName, name -> JsonSchemas.compile(toolSchemaService.getInputSchemaOrThrow(name)));
		JsonNode data = objectMapper.valueToTree(arguments == null ? Map.of() : arguments);
		List<String> violations = JsonSchemas.violations(schema, data);
		if (!violations.isEmpty()) {
			throw new ToolArgumentsException(toolName, violations);
		}
	}
}
