package de.ibikus.appa.charon.core.subscription;

import java.util.ArrayDeque;
import java.util.Map;
import java.util.Optional;
import java.util.Queue;

import tools.jackson.databind.node.ObjectNode;

/** The changes one client wants to hear about, and those it has not been told yet. Thread-safe. */
public final class Subscription {

	/**
	 * @param prompts   changes of the list of prompts
	 * @param resources changes of the list of resources
	 * @param uris      single resources: canonical URI to the URI the client uses
	 */
	public record Filter(boolean prompts, boolean resources, Map<String, String> uris) {

		public Filter {
			uris = Map.copyOf(uris);
		}
	}

	private final Filter filter;
	/** Cannot grow without limit, because a message that is already waiting is not added again. */
	private final Queue<ObjectNode> waiting = new ArrayDeque<>();
	private boolean closed;

	Subscription(Filter filter) {
		this.filter = filter;
	}

	Filter filter() {
		return filter;
	}

	synchronized void post(ObjectNode message) {
		if (!closed && !waiting.contains(message)) {
			waiting.add(message);
			notifyAll();
		}
	}

	/** Waits for the next message; empty once the subscription is closed. */
	public synchronized Optional<ObjectNode> next() throws InterruptedException {
		while (!closed && waiting.isEmpty()) {
			wait();
		}
		return closed ? Optional.empty() : Optional.of(waiting.remove());
	}

	public synchronized void close() {
		closed = true;
		notifyAll();
	}
}
