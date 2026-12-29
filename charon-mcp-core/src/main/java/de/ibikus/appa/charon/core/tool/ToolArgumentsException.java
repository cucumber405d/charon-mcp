package de.ibikus.appa.charon.core.tool;

import java.util.List;

import de.ibikus.appa.charon.api.error.ToolException;

/** Tool arguments do not match the tool's input schema. A tool error, so that the model can correct itself. */
public class ToolArgumentsException extends ToolException {

	private static final long serialVersionUID = 1L;

	public ToolArgumentsException(String toolName, List<String> violations) {
		super("Invalid arguments for tool '" + toolName + "': " + String.join("; ", violations));
	}
}
