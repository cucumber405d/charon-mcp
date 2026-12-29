package de.ibikus.appa.charon.core.rpc;

import de.ibikus.appa.charon.api.error.McpException;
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
