package de.ibikus.appa.charon.core.session;

import java.time.Duration;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Queue;
import java.util.concurrent.CompletableFuture;

import de.ibikus.appa.charon.api.tool.LogLevel;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * State of one client between {@code initialize} and the end of the session: running requests, log level and
 * the messages that belong to no request. Thread-safe.
 * <p>
 * Such messages wait in an outbox until the client opens a stream. There is at most one stream: opening a new
 * one ends the previous, because a message must not be sent twice and a broken connection may go unnoticed.
 */
public final class McpSession {

	private static final int OUTBOX_LIMIT = 100;
	private static final int SUBSCRIPTION_LIMIT = 1000;

	private final String id;
	private final String protocolVersion;
	private final String owner;
	private final ObjectNode clientCapabilities;

	private final Map<JsonNode, CancellationSource> running = new HashMap<>();
	/** Requests of the server the client has not answered yet. */
	private final Map<JsonNode, CompletableFuture<ObjectNode>> asked = new HashMap<>();
	private final Queue<ObjectNode> outbox = new ArrayDeque<>();
	/** Canonical URI to the URI the client uses. */
	private final Map<String, String> subscriptions = new HashMap<>();
	private LogLevel logLevel = LogLevel.INFO;
	private boolean initialized;
	private boolean closed;
	private int stream;

	/** @param owner name of the authenticated caller, {@code null} without authentication */
	McpSession(String id, String protocolVersion, String owner, ObjectNode clientCapabilities) {
		this.id = id;
		this.protocolVersion = protocolVersion;
		this.owner = owner;
		this.clientCapabilities = clientCapabilities;
	}

	public String id() {
		return id;
	}

	/** The revision negotiated in {@code initialize}. */
	public String protocolVersion() {
		return protocolVersion;
	}

	/** What the client has declared in {@code initialize}. */
	public ObjectNode clientCapabilities() {
		return clientCapabilities;
	}

	String owner() {
		return owner;
	}

	/** The client is ready for messages that belong to no request. */
	public synchronized void markInitialized() {
		initialized = true;
	}

	public synchronized LogLevel logLevel() {
		return logLevel;
	}

	public synchronized void setLogLevel(LogLevel level) {
		logLevel = level;
	}

	/** @return empty if a request with this id is already running */
	public synchronized Optional<CancellationSource> begin(JsonNode requestId) {
		CancellationSource source = new CancellationSource();
		return running.putIfAbsent(requestId, source) == null ? Optional.of(source) : Optional.empty();
	}

	public synchronized void end(JsonNode requestId) {
		running.remove(requestId);
	}

	/** Registers a request of the server before it is sent; {@link #forgetResponse} must follow. */
	public synchronized CompletableFuture<ObjectNode> expectResponse(JsonNode requestId) {
		CompletableFuture<ObjectNode> response = new CompletableFuture<>();
		asked.put(requestId, response);
		return response;
	}

	public synchronized void forgetResponse(JsonNode requestId) {
		asked.remove(requestId);
	}

	/** Takes a response of the client; one that nobody waits for is ignored. */
	public void respond(ObjectNode response) {
		CompletableFuture<ObjectNode> waiting;
		synchronized (this) {
			waiting = asked.get(response.path("id"));
		}
		if (waiting != null) {
			waiting.complete(response);
		}
	}

	/** Cancels a running request; unknown ids are ignored, the request may just have finished. */
	public void cancel(JsonNode requestId) {
		CancellationSource source;
		synchronized (this) {
			source = running.get(requestId);
		}
		if (source != null) {
			source.cancel();
		}
	}

	/**
	 * @param canonicalUri URI under which the server reports changes
	 * @param uri          URI as written by the client, used in the notifications
	 * @return {@code false} if the session has too many subscriptions
	 */
	public synchronized boolean subscribe(String canonicalUri, String uri) {
		if (subscriptions.size() >= SUBSCRIPTION_LIMIT && !subscriptions.containsKey(canonicalUri)) {
			return false;
		}
		subscriptions.put(canonicalUri, uri);
		return true;
	}

	public synchronized void unsubscribe(String canonicalUri) {
		subscriptions.remove(canonicalUri);
	}

	synchronized Optional<String> subscription(String canonicalUri) {
		return Optional.ofNullable(subscriptions.get(canonicalUri));
	}

	synchronized boolean isBusy() {
		return !running.isEmpty();
	}

	/** Queues a message that belongs to no request. A message that is already waiting is not queued again. */
	synchronized void post(ObjectNode message) {
		if (initialized && !closed && outbox.size() < OUTBOX_LIMIT && !outbox.contains(message)) {
			outbox.add(message);
			notifyAll();
		}
	}

	/** Opens the stream for messages that belong to no request. @return its number for {@link #next} */
	public synchronized int openStream() {
		stream++;
		notifyAll();
		return stream;
	}

	/** @return {@code false} once the session is closed or another stream has replaced this one */
	public synchronized boolean isOpen(int streamNumber) {
		return !closed && stream == streamNumber;
	}

	/** Waits for the next message; empty after the timeout or when the stream is no longer open. */
	public synchronized Optional<ObjectNode> next(int streamNumber, Duration timeout) throws InterruptedException {
		long deadline = System.nanoTime() + timeout.toNanos();
		while (isOpen(streamNumber) && outbox.isEmpty()) {
			long millis = (deadline - System.nanoTime()) / 1_000_000;
			if (millis <= 0) {
				return Optional.empty();
			}
			wait(millis);
		}
		return isOpen(streamNumber) ? Optional.of(outbox.remove()) : Optional.empty();
	}

	/** Ends the stream and cancels all running requests. */
	void close() {
		List<CancellationSource> toCancel;
		synchronized (this) {
			closed = true;
			toCancel = List.copyOf(running.values());
			notifyAll();
		}
		toCancel.forEach(CancellationSource::cancel);
	}
}
