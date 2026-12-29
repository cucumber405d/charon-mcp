package de.ibikus.appa.charon.core.schema;

import com.github.victools.jsonschema.generator.Option;
import com.github.victools.jsonschema.generator.OptionPreset;
import com.github.victools.jsonschema.generator.SchemaGenerator;
import com.github.victools.jsonschema.generator.SchemaGeneratorConfigBuilder;
import com.github.victools.jsonschema.generator.SchemaVersion;
import com.github.victools.jsonschema.module.jackson.JacksonOption;
import com.github.victools.jsonschema.module.jackson.JacksonSchemaModule;
import com.github.victools.jsonschema.module.jakarta.validation.JakartaValidationModule;
import com.github.victools.jsonschema.module.jakarta.validation.JakartaValidationOption;

import tools.jackson.databind.node.ObjectNode;

/**
 * Derives JSON Schemas (2020-12) from Java types, so that the type is the only source of truth. Required
 * properties: {@code @NotNull}, {@code @NotBlank}, {@code @NotEmpty}, {@code @JsonProperty(required = true)} and
 * primitives. Descriptions come from {@code @JsonPropertyDescription}.
 */
public final class JsonSchemaGenerator {

	private final SchemaGenerator input = generator(true);
	private final SchemaGenerator output = generator(false);

	/** Schema for arguments: unknown properties are not allowed. */
	public synchronized ObjectNode inputSchema(Class<?> type) {
		return requireObject(type, input.generateSchema(type));
	}

	/** Schema for results: open for additional properties. */
	public synchronized ObjectNode outputSchema(Class<?> type) {
		return requireObject(type, output.generateSchema(type));
	}

	private static ObjectNode requireObject(Class<?> type, ObjectNode schema) {
		if (!"object".equals(schema.path("type").asString(""))) {
			throw new IllegalArgumentException("MCP needs an object schema, but " + type.getName() + " gives " + schema);
		}
		return schema;
	}

	private static SchemaGenerator generator(boolean strict) {
		SchemaGeneratorConfigBuilder builder = new SchemaGeneratorConfigBuilder(SchemaVersion.DRAFT_2020_12,
				OptionPreset.PLAIN_JSON)
				.with(new JacksonSchemaModule(JacksonOption.RESPECT_JSONPROPERTY_REQUIRED))
				.with(new JakartaValidationModule(JakartaValidationOption.NOT_NULLABLE_FIELD_IS_REQUIRED));
		if (strict) {
			builder.with(Option.FORBIDDEN_ADDITIONAL_PROPERTIES_BY_DEFAULT);
		}
		builder.forFields().withRequiredCheck(field -> field.getType().isPrimitive());
		return new SchemaGenerator(builder.build());
	}
}
