package de.ibikus.appa.charon.api.tool;

import java.util.concurrent.CancellationException;

/** The client can cancel a running call; the tool has to cooperate. */
public interface CancellationToken {

	boolean isCancelled();

	/**
	 * Registers an action that stops the work, such as cancelling a database statement. It runs at once if the
	 * call is already cancelled.
	 */
	void onCancel(Runnable action);

	default void throwIfCancelled() {
		if (isCancelled()) {
			throw new CancellationException("Cancelled by the client");
		}
	}
}
