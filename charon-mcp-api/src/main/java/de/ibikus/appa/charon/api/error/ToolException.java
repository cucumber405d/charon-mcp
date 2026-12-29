package de.ibikus.appa.charon.api.error;

/**
 * A tool failed for a reason the model should know and can react to. The message reaches the client in a
 * result with {@code isError: true}, so it must be client-safe.
 */
public class ToolException extends RuntimeException implements ClientSafeException {

	private static final long serialVersionUID = 1L;

	public ToolException(String message) {
		super(message);
	}

	public ToolException(String message, Throwable cause) {
		super(message, cause);
	}
}
