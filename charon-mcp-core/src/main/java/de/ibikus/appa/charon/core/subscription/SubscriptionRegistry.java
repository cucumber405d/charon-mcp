package de.ibikus.appa.charon.core.subscription;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

import de.ibikus.appa.charon.api.error.McpException;
import de.ibikus.appa.charon.core.rpc.JsonRpcMessages;

/** The open subscriptions of all clients. */
public final class SubscriptionRegistry {

	private final int maxSubscriptions;
	private final Set<Subscription> open = ConcurrentHashMap.newKeySet();

	public SubscriptionRegistry(int maxSubscriptions) {
		this.maxSubscriptions = maxSubscriptions;
	}

	/** @throws McpException if there are too many */
	public Subscription open(Subscription.Filter filter) {
		if (open.size() >= maxSubscriptions) {
			throw new McpException(McpException.INTERNAL_ERROR, "Too many open subscriptions");
		}
		Subscription subscription = new Subscription(filter);
		open.add(subscription);
		return subscription;
	}

	public void remove(Subscription subscription) {
		open.remove(subscription);
		subscription.close();
	}

	public void promptsChanged() {
		forEach(subscription -> {
			if (subscription.filter().prompts()) {
				subscription.post(JsonRpcMessages.promptsChanged());
			}
		});
	}

	public void resourcesChanged() {
		forEach(subscription -> {
			if (subscription.filter().resources()) {
				subscription.post(JsonRpcMessages.resourcesChanged());
			}
		});
	}

	public void resourceUpdated(String canonicalUri) {
		forEach(subscription -> {
			String uri = subscription.filter().uris().get(canonicalUri);
			if (uri != null) {
				subscription.post(JsonRpcMessages.resourceUpdated(uri));
			}
		});
	}

	/** Ends all subscriptions, for the shutdown of the server. */
	public void closeAll() {
		forEach(Subscription::close);
	}

	private void forEach(Consumer<Subscription> action) {
		open.forEach(action);
	}
}
