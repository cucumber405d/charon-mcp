package de.ibikus.appa.charon.api.tool;

import de.ibikus.appa.charon.api.caller.Caller;

/** What the engine gives a tool besides its input: the caller and the way back to the client. All methods may be called from any thread. */
public interface ToolContext extends Caller {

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
