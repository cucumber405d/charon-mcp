package de.ibikus.appa.charon.core.handler;

import java.util.Map;

import de.ibikus.appa.charon.api.error.McpException;
import de.ibikus.appa.charon.core.resource.ResourceRegistry;
import de.ibikus.appa.charon.core.rpc.Era;
import de.ibikus.appa.charon.core.rpc.McpMethodHandler;
import de.ibikus.appa.charon.core.rpc.Params;
import de.ibikus.appa.charon.core.rpc.RequestContext;
import de.ibikus.appa.charon.core.session.McpSession;
import tools.jackson.databind.node.ObjectNode;

/**
 * {@code resources/subscribe} and {@code resources/unsubscribe}. The resource need not exist yet: the client then
 * learns when it appears.
 */
public final class SubscriptionHandler implements McpMethodHandler {

	private final ResourceRegistry resources;
	private final boolean subscribe;

	private SubscriptionHandler(ResourceRegistry resources, boolean subscribe) {
		this.resources = resources;
		this.subscribe = subscribe;
	}

	public static McpMethodHandler subscribe(ResourceRegistry resources) {
		return new SubscriptionHandler(resources, true);
	}

	public static McpMethodHandler unsubscribe(ResourceRegistry resources) {
		return new SubscriptionHandler(resources, false);
	}

	@Override
	public String method() {
		return subscribe ? "resources/subscribe" : "resources/unsubscribe";
	}

	@Override
	public boolean supports(Era era) {
		return era == Era.LEGACY;
	}

	@Override
	public Object handle(ObjectNode params, RequestContext context) {
		if (!resources.reportsChanges()) {
			throw new McpException(McpException.METHOD_NOT_FOUND, "Method not found: " + method());
		}
		String uri = Params.requiredString(params, "uri");
		String canonical = resources.canonicalUri(uri, context);
		McpSession session = context.session()
				.orElseThrow(() -> new McpException(McpException.INVALID_REQUEST, "Subscriptions need a session"));
		if (!subscribe) {
			session.unsubscribe(canonical);
		} else if (!session.subscribe(canonical, uri)) {
			throw McpException.invalidParams("Too many subscriptions in this session");
		}
		return Map.of();
	}
}
