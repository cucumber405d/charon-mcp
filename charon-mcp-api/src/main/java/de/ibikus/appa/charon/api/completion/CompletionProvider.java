package de.ibikus.appa.charon.api.completion;

import java.util.List;

/** Suggests values while the user fills in an argument of a prompt or a resource template. */
@FunctionalInterface
public interface CompletionProvider {

	/**
	 * @return all matching values, best first; empty if this provider has nothing to suggest. The engine limits
	 *         the number of values sent to the client.
	 */
	List<String> complete(CompletionRequest request);
}
