package de.ibikus.appa.charon.core.rpc;

import tools.jackson.databind.node.ObjectNode;

/** Answers one MCP request method. A new method is a new handler; the dispatcher does not change. */
public interface McpMethodHandler {

	/** The JSON-RPC method, e.g. {@code tools/call}. */
	String method();

	/**
	 * @param params parameters of the request; an empty object if the client sent none
	 * @return the result, serialised to JSON by the dispatcher
	 * @throws de.ibikus.appa.charon.api.error.McpException for a protocol error
	 */
	Object handle(ObjectNode params, RequestContext context);
}
