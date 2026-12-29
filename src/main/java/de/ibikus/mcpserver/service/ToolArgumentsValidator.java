package de.ibikus.mcpserver.service;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Component;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.networknt.schema.JsonSchema;
import com.networknt.schema.JsonSchemaFactory;
import com.networknt.schema.SpecVersion;
import com.networknt.schema.SpecVersionDetector;
import com.networknt.schema.ValidationMessage;

/**
 * Validates tool arguments against the tool's input JSON Schema before the tool runs.
 * Compiled schemas are cached per tool.
 */
@Component
public class ToolArgumentsValidator {

	private final ToolSchemaService toolSchemaService;
	private final ObjectMapper objectMapper;
	private final Map<String, JsonSchema> cache = new ConcurrentHashMap<>();

	public ToolArgumentsValidator(ToolSchemaService toolSchemaService, ObjectMapper objectMapper) {
		this.toolSchemaService = toolSchemaService;
		this.objectMapper = objectMapper;
	}

	/** @throws ToolArgumentsException if the arguments do not match the schema */
	public void validate(String toolName, Map<String, Object> arguments) {
		JsonSchema schema = cache.computeIfAbsent(toolName, this::compile);
		JsonNode data = objectMapper.valueToTree(arguments == null ? Map.of() : arguments);
		Set<ValidationMessage> errors = schema.validate(data);
		if (!errors.isEmpty()) {
			List<String> violations = errors.stream().map(ValidationMessage::getMessage).sorted().toList();
			throw new ToolArgumentsException(toolName, violations);
		}
	}

	private JsonSchema compile(String toolName) {
		JsonNode schemaNode = toolSchemaService.getInputSchemaOrThrow(toolName);
		SpecVersion.VersionFlag version = schemaNode.has("$schema")
				? SpecVersionDetector.detect(schemaNode)
				: SpecVersion.VersionFlag.V7;
		return JsonSchemaFactory.getInstance(version).getSchema(schemaNode);
	}
}
