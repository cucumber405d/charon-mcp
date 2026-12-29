package de.ibikus.mcpserver.sandbox;

import de.ibikus.mcpserver.error.ClientSafeException;

/** Access outside the sandbox or to a file type that is not allowed. The message names only the client's input. */
public class SandboxAccessException extends SecurityException implements ClientSafeException {

	private static final long serialVersionUID = 1L;

	public SandboxAccessException(String message) {
		super(message);
	}
}
