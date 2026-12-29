package de.ibikus.appa.charon.core.schema;

import java.util.List;

import com.networknt.schema.Error;
import com.networknt.schema.Schema;
import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.SpecificationVersion;

import tools.jackson.databind.JsonNode;

/**
 * Compiles and applies JSON Schemas (networknt). A schema that declares {@code $schema} is read in that
 * dialect; one without it is read as JSON Schema 2020-12, the dialect of the MCP specification.
 */
public final class JsonSchemas {

	private static final SchemaRegistry REGISTRY = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12);

	private JsonSchemas() {
	}

	public static Schema compile(JsonNode schema) {
		return REGISTRY.getSchema(schema);
	}

	/** @return human-readable violations, sorted; empty if the data is valid */
	public static List<String> violations(Schema schema, JsonNode data) {
		return schema.validate(data).stream().map(Error::toString).sorted().toList();
	}
}
