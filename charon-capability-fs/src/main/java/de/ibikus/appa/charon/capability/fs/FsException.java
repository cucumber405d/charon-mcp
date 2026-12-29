package de.ibikus.appa.charon.capability.fs;

import de.ibikus.appa.charon.api.error.ClientSafeException;

/** A file operation failed. The message names only the client's path; the cause keeps the details for the log. */
class FsException extends RuntimeException implements ClientSafeException {

	private static final long serialVersionUID = 1L;

	FsException(String message) {
		super(message);
	}

	FsException(String message, Throwable cause) {
		super(message, cause);
	}
}
