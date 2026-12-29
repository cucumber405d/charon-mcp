package de.ibikus.appa.charon.core.tool;

import com.fasterxml.jackson.annotation.JsonInclude;

import de.ibikus.appa.charon.api.tool.ToolAnnotations;
import tools.jackson.databind.node.ObjectNode;

/** An entry of {@code tools/list} in the wire format of MCP. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ToolDefinition(String name, String title, String description, ObjectNode inputSchema,
		ObjectNode outputSchema, ToolAnnotations annotations) {
}
