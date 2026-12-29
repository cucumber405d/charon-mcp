package de.ibikus.appa.charon.core.tool;

import de.ibikus.appa.charon.api.tool.ToolContext;
import de.ibikus.appa.charon.api.tool.ToolDescriptor;
import tools.jackson.databind.node.ObjectNode;

/**
 * One call of a known and allowed tool.
 *
 * @param arguments as sent by the client, not validated yet; they may contain user data and must not be logged
 */
public record ToolCall(ToolDescriptor tool, ObjectNode arguments, ToolContext context) {
}
