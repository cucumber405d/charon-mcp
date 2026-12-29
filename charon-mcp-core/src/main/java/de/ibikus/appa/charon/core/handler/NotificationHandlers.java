package de.ibikus.appa.charon.core.handler;

import java.util.function.BiConsumer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import de.ibikus.appa.charon.core.rpc.McpNotificationHandler;
import de.ibikus.appa.charon.core.rpc.RequestContext;
import de.ibikus.appa.charon.core.session.McpSession;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

/** The notifications a client can send. */
public final class NotificationHandlers {

	private static final Logger log = LoggerFactory.getLogger(NotificationHandlers.class);

	private NotificationHandlers() {
	}

	/** {@code notifications/initialized}: the client is ready. */
	public static McpNotificationHandler initialized() {
		return handler("notifications/initialized", (session, params) -> session.markInitialized());
	}

	/** {@code notifications/cancelled}: the client no longer needs the response to one of its requests. */
	public static McpNotificationHandler cancelled() {
		return handler("notifications/cancelled", (session, params) -> {
			JsonNode requestId = params.get("requestId");
			if (requestId != null) {
				log.debug("Client cancels request id={}", requestId);
				session.cancel(requestId);
			}
		});
	}

	private static McpNotificationHandler handler(String method, BiConsumer<McpSession, ObjectNode> action) {
		return new McpNotificationHandler() {
			@Override
			public String method() {
				return method;
			}

			@Override
			public void handle(ObjectNode params, RequestContext context) {
				context.session().ifPresent(session -> action.accept(session, params));
			}
		};
	}
}
