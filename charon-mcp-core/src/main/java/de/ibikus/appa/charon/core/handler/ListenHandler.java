package de.ibikus.appa.charon.core.handler;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import de.ibikus.appa.charon.api.error.McpException;
import de.ibikus.appa.charon.core.resource.ResourceRegistry;
import de.ibikus.appa.charon.core.prompt.PromptRegistry;
import de.ibikus.appa.charon.core.rpc.Era;
import de.ibikus.appa.charon.core.rpc.JsonRpcMessages;
import de.ibikus.appa.charon.core.rpc.McpMethodHandler;
import de.ibikus.appa.charon.core.rpc.Params;
import de.ibikus.appa.charon.core.rpc.RequestContext;
import de.ibikus.appa.charon.core.subscription.Subscription;
import de.ibikus.appa.charon.core.subscription.SubscriptionRegistry;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * {@code subscriptions/listen}: tells the client about changes until it closes the connection or the server stops. The
 * request occupies its thread all the time and therefore needs a virtual one.
 */
public final class ListenHandler implements McpMethodHandler {

	private static final int MAX_URIS = 1000;

	private final SubscriptionRegistry subscriptions;
	private final ResourceRegistry resources;
	private final PromptRegistry prompts;

	public ListenHandler(SubscriptionRegistry subscriptions, ResourceRegistry resources, PromptRegistry prompts) {
		this.subscriptions = subscriptions;
		this.resources = resources;
		this.prompts = prompts;
	}

	@Override
	public String method() {
		return "subscriptions/listen";
	}

	@Override
	public boolean supports(Era era) {
		return era == Era.MODERN;
	}

	@Override
	public Object handle(ObjectNode params, RequestContext context) {
		if (!params.has("notifications")) {
			throw McpException.invalidParams("Missing params.notifications");
		}
		if (!context.reachesClient()) {
			throw McpException.invalidParams("The client must accept text/event-stream");
		}
		Subscription.Filter filter = filter(Params.optionalObject(params, "notifications"), context);
		JsonNode id = context.requestId();
		Subscription subscription = subscriptions.open(filter);
		try {
			context.cancellation().onCancel(subscription::close);
			context.send(JsonRpcMessages.forSubscription(id, JsonRpcMessages.subscribed(accepted(filter))));
			for (Optional<ObjectNode> message = subscription.next(); message.isPresent(); message = subscription.next()) {
				context.send(JsonRpcMessages.forSubscription(id, message.get()));
			}
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		} finally {
			subscriptions.remove(subscription);
		}
		return Map.of("_meta", Map.of(JsonRpcMessages.SUBSCRIPTION_ID, id));
	}

	/** What the client wants, without the changes the server does not notice. */
	private Subscription.Filter filter(ObjectNode wanted, RequestContext context) {
		List<String> requested = Params.stringList(wanted, "resourceSubscriptions");
		if (requested.size() > MAX_URIS) {
			throw McpException.invalidParams("Too many resourceSubscriptions, at most " + MAX_URIS);
		}
		Map<String, String> uris = new HashMap<>();
		requested.forEach(uri -> resources.observableUri(uri, context).ifPresent(canonical -> uris.put(canonical, uri)));
		return new Subscription.Filter(Params.flag(wanted, "promptsListChanged") && !prompts.isEmpty(),
				Params.flag(wanted, "resourcesListChanged") && resources.reportsChanges(), uris);
	}

	private static Map<String, Object> accepted(Subscription.Filter filter) {
		Map<String, Object> accepted = new LinkedHashMap<>();
		if (filter.prompts()) {
			accepted.put("promptsListChanged", true);
		}
		if (filter.resources()) {
			accepted.put("resourcesListChanged", true);
		}
		if (!filter.uris().isEmpty()) {
			accepted.put("resourceSubscriptions", filter.uris().values());
		}
		return accepted;
	}
}
