package de.ibikus.appa.charon.core.rpc;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;

import de.ibikus.appa.charon.api.error.McpException;
import de.ibikus.appa.charon.api.tool.LogLevel;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

/** Reads typed values from the parameters of a request; a wrong type is an invalid-params error. */
public final class Params {

	private Params() {
	}

	public static String requiredString(ObjectNode params, String name) {
		String value = optionalString(params, name);
		if (value == null || value.isBlank()) {
			throw McpException.invalidParams("Missing params." + name);
		}
		return value;
	}

	/** @return {@code null} if the parameter is missing */
	public static String optionalString(ObjectNode params, String name) {
		JsonNode value = params.get(name);
		if (value == null || value.isNull()) {
			return null;
		}
		if (!value.isString()) {
			throw McpException.invalidParams("params." + name + " must be a string");
		}
		return value.stringValue();
	}

	/**
	 * Reads an object whose values are strings. Numbers and booleans are accepted as well, {@code null} is left out.
	 */
	public static Map<String, String> strings(ObjectNode params, String name) {
		Map<String, String> strings = new LinkedHashMap<>();
		optionalObject(params, name).properties().forEach(entry -> {
			if (entry.getValue().isContainer()) {
				throw McpException.invalidParams("params." + name + "." + entry.getKey() + " must be a string");
			}
			if (!entry.getValue().isNull()) {
				strings.put(entry.getKey(), entry.getValue().asString());
			}
		});
		return strings;
	}

	/** @return an empty list if the parameter is missing */
	public static List<String> stringList(ObjectNode params, String name) {
		JsonNode value = params.get(name);
		if (value == null || value.isNull()) {
			return List.of();
		}
		if (!value.isArray() || value.valueStream().anyMatch(item -> !item.isString())) {
			throw McpException.invalidParams("params." + name + " must be a list of strings");
		}
		return value.valueStream().map(JsonNode::stringValue).toList();
	}

	/** @return {@code false} if the parameter is missing */
	public static boolean flag(ObjectNode params, String name) {
		JsonNode value = params.get(name);
		if (value == null || value.isNull()) {
			return false;
		}
		if (!value.isBoolean()) {
			throw McpException.invalidParams("params." + name + " must be a boolean");
		}
		return value.booleanValue();
	}

	public static LogLevel logLevel(ObjectNode params, String name) {
		String value = requiredString(params, name);
		return Stream.of(LogLevel.values()).filter(level -> level.name().toLowerCase(Locale.ROOT).equals(value))
				.findFirst().orElseThrow(() -> McpException.invalidParams("Unknown log level: " + value));
	}

	/** @return an empty object if the parameter is missing */
	public static ObjectNode optionalObject(ObjectNode params, String name) {
		JsonNode value = params.get(name);
		if (value == null || value.isNull()) {
			return params.objectNode();
		}
		if (value instanceof ObjectNode object) {
			return object;
		}
		throw McpException.invalidParams("params." + name + " must be an object");
	}
}
