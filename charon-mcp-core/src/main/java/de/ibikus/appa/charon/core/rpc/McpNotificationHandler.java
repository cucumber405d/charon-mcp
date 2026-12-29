package de.ibikus.appa.charon.core.rpc;

import tools.jackson.databind.node.ObjectNode;

/** Handles one notification of the client. Notifications have no response, errors are only logged. */
public interface McpNotificationHandler {

	/** The JSON-RPC method, e.g. {@code notifications/cancelled}. */
	String method();

	void handle(ObjectNode params, RequestContext context);
}
