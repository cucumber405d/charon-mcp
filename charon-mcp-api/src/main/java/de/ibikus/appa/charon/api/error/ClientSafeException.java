package de.ibikus.appa.charon.api.error;

/**
 * Marker for exceptions whose message is safe to show to an MCP client: it describes the problem in terms
 * of the client's own input (relative paths, argument names) and contains no server paths, stack details
 * or data from other users. Every other exception is reported to the client only as a generic failure.
 */
public interface ClientSafeException {

	String getMessage();
}
