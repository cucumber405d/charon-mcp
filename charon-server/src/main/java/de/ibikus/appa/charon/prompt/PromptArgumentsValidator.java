package de.ibikus.appa.charon.prompt;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;

import de.ibikus.appa.charon.core.schema.JsonSchemas;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/** Converts prompt arguments to the types of the prompt's input JSON Schema and validates them against it. */
@Component
public class PromptArgumentsValidator {

	private final ObjectMapper mapper = JsonMapper.builder().build();

	/**
	 * MCP transmits prompt arguments as strings. Values of properties declared as integer, number or boolean are
	 * converted; what cannot be converted stays a string, so that the validation reports it.
	 *
	 * @throws PromptValidationException if the converted arguments do not match the schema
	 */
	public Map<String, Object> convertAndValidate(Map<String, Object> schema, Map<String, String> arguments) {
		Map<String, Object> converted = new LinkedHashMap<>();
		Map<?, ?> properties = schema.get("properties") instanceof Map<?, ?> map ? map : Map.of();
		arguments.forEach((name, value) -> {
			Object type = properties.get(name) instanceof Map<?, ?> property ? property.get("type") : null;
			converted.put(name, convert(type, value));
		});
		validate(schema, converted);
		return converted;
	}

	/** @throws PromptValidationException if the arguments do not match the schema */
	public void validate(Map<String, Object> schema, Map<String, Object> arguments) {
		List<PromptValidationError> errors = JsonSchemas.compile(mapper.valueToTree(schema))
				.validate(mapper.valueToTree(arguments)).stream()
				.map(e -> new PromptValidationError(String.valueOf(e.getInstanceLocation()), e.getMessage())).toList();
		if (!errors.isEmpty()) {
			throw new PromptValidationException(errors);
		}
	}

	private static Object convert(Object type, String value) {
		String text = value.trim();
		try {
			return switch (type instanceof String name ? name : "string") {
			case "integer" -> Long.valueOf(text);
			case "number" -> Double.valueOf(text);
			case "boolean" -> text.equalsIgnoreCase("true") ? (Object) true
					: text.equalsIgnoreCase("false") ? (Object) false : value;
			default -> value;
			};
		} catch (NumberFormatException e) {
			return value;
		}
	}
}
