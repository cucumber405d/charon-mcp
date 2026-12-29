package de.ibikus.appa.charon.apidocs;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;

import org.springframework.core.io.ClassPathResource;

import de.ibikus.appa.charon.core.tool.ToolDefinition;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;
import tools.jackson.dataformat.yaml.YAMLMapper;

/** The contract {@code api-docs/openapi.yaml}, completed with what only the running server knows: version and tools. */
final class OpenApiDocument {

	private static final String SCHEMAS = "#/components/schemas/";
	private static final String LOCAL_DEFINITION = "#/$defs/";

	private OpenApiDocument() {
	}

	static ObjectNode contract() {
		try (InputStream input = new ClassPathResource("api-docs/openapi.yaml").getInputStream()) {
			return (ObjectNode) new YAMLMapper().readTree(input);
		} catch (IOException e) {
			throw new IllegalStateException("Cannot read the OpenAPI document", e);
		}
	}

	static ObjectNode of(String version, List<ToolDefinition> tools) {
		ObjectNode document = contract();
		document.withObject("/info").put("version", version);
		ObjectNode schemas = document.withObject("/components/schemas");
		for (ToolDefinition tool : tools) {
			add(schemas, tool.name() + ".arguments", tool.description(), tool.inputSchema());
			if (tool.outputSchema() != null) {
				add(schemas, tool.name() + ".result", "structuredContent of " + tool.name(), tool.outputSchema());
			}
		}
		return document;
	}

	private static void add(ObjectNode schemas, String name, String description, ObjectNode schema) {
		ObjectNode copy = schema.deepCopy();
		copy.remove("$schema");
		copy.put("description", description);
		relocate(copy, SCHEMAS + name + "/$defs/");
		schemas.set(name, copy);
	}

	/** In a schema of its own a reference starts at the schema, here it starts at the document. */
	private static void relocate(JsonNode node, String definitions) {
		if (node instanceof ObjectNode object && object.path("$ref").asString("").startsWith(LOCAL_DEFINITION)) {
			object.put("$ref", definitions + object.get("$ref").asString().substring(LOCAL_DEFINITION.length()));
		}
		if (node instanceof ObjectNode || node instanceof ArrayNode) {
			node.forEach(child -> relocate(child, definitions));
		}
	}
}
