package de.ibikus.appa.charon.core.tool;

import com.networknt.schema.Schema;

import de.ibikus.appa.charon.api.tool.McpTool;

/**
 * A tool with its published definition and compiled schemas.
 *
 * @param outputSchema {@code null} for tools without structured output
 */
record RegisteredTool<I, O>(McpTool<I, O> tool, ToolDefinition definition, Schema inputSchema, Schema outputSchema) {
}
