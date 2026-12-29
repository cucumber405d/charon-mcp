package de.ibikus.appa.charon.sandbox;

import de.ibikus.appa.charon.api.error.ClientSafeException;

/**
 * A file operation inside the sandbox failed (missing file, file exists, not text, I/O error).
 * The message names only the client's relative path; the cause keeps the details for the server log.
 */
public class SandboxFileException extends RuntimeException implements ClientSafeException {

	private static final long serialVersionUID = 1L;

	public SandboxFileException(String message) {
		super(message);
	}

	public SandboxFileException(String message, Throwable cause) {
		super(message, cause);
	}
}
