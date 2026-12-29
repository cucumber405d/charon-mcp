package de.ibikus.appa.charon.api.tool;

import java.security.Principal;
import java.util.Optional;

/** What the engine gives a tool besides its input. All methods may be called from any thread. */
public interface ToolContext {

	/** The authenticated caller; empty if the server runs without authentication. */
	Optional<Principal> principal();

	/** Reports progress to the client; does nothing if the client did not ask for it. */
	ProgressReporter progress();

	/** Tells whether the client has cancelled the call. Long-running tools must check it. */
	CancellationToken cancellation();

	/**
	 * Sends a log message to the client if its log level allows it. The data reaches the user of the client:
	 * no credentials, personal data or internals of the server.
	 *
	 * @param logger name of the source, e.g. {@code fs.search}
	 * @param data   any value that can be serialised to JSON
	 */
	void log(LogLevel level, String logger, Object data);
}
