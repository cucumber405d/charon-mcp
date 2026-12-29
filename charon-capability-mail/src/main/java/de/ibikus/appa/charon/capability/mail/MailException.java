package de.ibikus.appa.charon.capability.mail;

import de.ibikus.appa.charon.api.error.ClientSafeException;

/** A mail operation was refused or failed. The message names no server and no account; the cause keeps the details. */
public class MailException extends RuntimeException implements ClientSafeException {

	private static final long serialVersionUID = 1L;

	public MailException(String message) {
		super(message);
	}

	public MailException(String message, Throwable cause) {
		super(message, cause);
	}
}
