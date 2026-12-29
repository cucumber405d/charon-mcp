package de.ibikus.appa.charon.service;

import java.util.List;

import de.ibikus.appa.charon.error.ClientSafeException;

/** Tool arguments do not match the tool's input schema. Reported to the client as a tool error so the model can correct itself. */
public class ToolArgumentsException extends RuntimeException implements ClientSafeException {

	private static final long serialVersionUID = 1L;

	private final List<String> violations;

	public ToolArgumentsException(String toolName, List<String> violations) {
		super("Invalid arguments for tool '" + toolName + "': " + String.join("; ", violations));
		this.violations = List.copyOf(violations);
	}

	public List<String> getViolations() {
		return violations;
	}
}
