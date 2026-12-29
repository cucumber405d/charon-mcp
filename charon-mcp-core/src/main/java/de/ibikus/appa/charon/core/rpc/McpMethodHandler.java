package de.ibikus.appa.charon.core.rpc;

import java.time.Duration;
import java.util.Optional;

import tools.jackson.databind.node.ObjectNode;

/** Answers one MCP request method. A new method is a new handler; the dispatcher does not change. */
public interface McpMethodHandler {

	/** {@link #cacheTtl} of what changes only when the server restarts: short, because clients do not notice that. */
	Duration FIXED_UNTIL_RESTART = Duration.ofMinutes(5);

	/** The JSON-RPC method, e.g. {@code tools/call}. */
	String method();

	/** Whether the method exists in the revisions of this era; by default in all. */
	default boolean supports(Era era) {
		return true;
	}

	/** How long a client may use the result again; empty if MCP does not allow caching for this method. */
	default Optional<Duration> cacheTtl() {
		return Optional.empty();
	}

	/**
	 * @param params parameters of the request; an empty object if the client sent none
	 * @return the result, serialised to JSON by the dispatcher
	 * @throws de.ibikus.appa.charon.api.error.McpException for a protocol error
	 */
	Object handle(ObjectNode params, RequestContext context);
}
