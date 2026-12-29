package de.ibikus.appa.charon.capability.db;

import de.ibikus.appa.charon.api.error.ClientSafeException;

/** A query was refused or failed. The message contains no connection data; the cause keeps the details for the log. */
class DbException extends RuntimeException implements ClientSafeException {

	private static final long serialVersionUID = 1L;

	DbException(String message) {
		super(message);
	}

	DbException(String message, Throwable cause) {
		super(message, cause);
	}
}
