package de.ibikus.appa.charon.core.rpc;

import java.security.Principal;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import de.ibikus.appa.charon.api.caller.Caller;
import de.ibikus.appa.charon.api.tool.LogLevel;
import de.ibikus.appa.charon.api.tool.ProgressReporter;
import de.ibikus.appa.charon.api.tool.ToolContext;
import de.ibikus.appa.charon.core.session.CancellationSource;
import de.ibikus.appa.charon.core.session.McpSession;
import de.ibikus.appa.charon.core.session.MessageSink;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.JsonNodeFactory;
import tools.jackson.databind.node.ObjectNode;

/** What is known about a message besides its content: the caller, its revision and the way back to the client. */
public final class RequestContext implements ToolContext {

	private static final ProgressReporter NO_PROGRESS = (progress, total, message) -> {
	};

	private final Caller caller;
	/** {@code null} in the modern era and for {@code initialize}. */
	private final McpSession session;
	/** {@code null} in the legacy era. */
	private final RequestMeta meta;
	private final MessageSink sink;
	private final JsonNode requestId;
	private final ProgressReporter progress;
	private final CancellationSource cancellation;
	private final ClientInput input;

	private RequestContext(Caller caller, McpSession session, RequestMeta meta, MessageSink sink, JsonNode requestId,
			ProgressReporter progress, CancellationSource cancellation, ClientInput input) {
		this.caller = caller;
		this.session = session;
		this.meta = meta;
		this.sink = sink;
		this.requestId = requestId;
		this.progress = progress;
		this.cancellation = cancellation;
		this.input = input;
	}

	/**
	 * For the legacy era.
	 *
	 * @param session {@code null} for {@code initialize}
	 */
	public static RequestContext of(Caller caller, McpSession session, MessageSink sink) {
		return new RequestContext(caller, session, null, sink, null, NO_PROGRESS, new CancellationSource(),
				null);
	}

	/**
	 * For the modern era.
	 *
	 * @param sink         {@link MessageSink#NONE} if the client accepts only the result
	 * @param cancellation cancelled by the transport when the client closes the connection
	 */
	public static RequestContext modern(Caller caller, RequestMeta meta, MessageSink sink,
			CancellationSource cancellation) {
		return new RequestContext(caller, null, meta, sink, null, NO_PROGRESS, cancellation, null);
	}

	/** Without authentication and session. */
	public static RequestContext anonymous() {
		return of(Caller.UNRESTRICTED, null, MessageSink.NONE);
	}

	/** @param progressToken {@code null} if the client wants no progress */
	RequestContext forRequest(JsonNode id, JsonNode progressToken, CancellationSource source) {
		return new RequestContext(caller, session, meta, sink, id,
				progressToken == null ? progress : new ProgressNotifier(progressToken, sink), source, input);
	}

	/** The same request with the answers of the client. */
	public RequestContext withInput(ClientInput newInput) {
		return new RequestContext(caller, session, meta, sink, requestId, progress, cancellation, newInput);
	}

	/** What the client has added to a repeated call; only in the modern era. */
	public Optional<ClientInput> input() {
		return era() == Era.MODERN ? Optional.ofNullable(input) : Optional.empty();
	}

	/** What the client can do, as it has declared it with this request or at the start of the session. */
	public ObjectNode clientCapabilities() {
		if (meta != null) {
			return meta.clientCapabilities();
		}
		return session == null ? JsonNodeFactory.instance.objectNode() : session.clientCapabilities();
	}

	/**
	 * Legacy era: sends a request to the client on the stream of the current one and waits for the response.
	 *
	 * @return the result; empty if the client has answered with an error or not in time, or has cancelled the call
	 */
	public Optional<JsonNode> ask(String method, ObjectNode params, Duration timeout) {
		if (session == null || !reachesClient()) {
			throw new IllegalStateException("The client cannot receive requests");
		}
		JsonNode id = JsonNodeFactory.instance.stringNode(UUID.randomUUID().toString());
		CompletableFuture<ObjectNode> response = session.expectResponse(id);
		cancellation.onCancel(() -> response.cancel(false));
		try {
			sink.send(JsonRpcMessages.request(id, method, params));
			return Optional.ofNullable(response.get(timeout.toNanos(), TimeUnit.NANOSECONDS).get("result"));
		} catch (TimeoutException | CancellationException e) {
			sink.send(JsonRpcMessages.cancelled(id));
			return Optional.empty();
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			return Optional.empty();
		} catch (ExecutionException e) {
			throw new IllegalStateException(e);
		} finally {
			session.forgetResponse(id);
		}
	}

	public Era era() {
		return meta == null ? Era.LEGACY : Era.MODERN;
	}

	/** The JSON-RPC id of the request that is being answered. */
	public JsonNode requestId() {
		return requestId;
	}

	/** Whether the client can receive messages before the result. */
	public boolean reachesClient() {
		return sink != MessageSink.NONE;
	}

	/** Sends a notification that belongs to this request. */
	public void send(ObjectNode notification) {
		sink.send(notification);
	}

	@Override
	public Optional<Principal> principal() {
		return caller.principal();
	}

	@Override
	public boolean hasScope(String scope) {
		return caller.hasScope(scope);
	}

	public Optional<McpSession> session() {
		return Optional.ofNullable(session);
	}

	@Override
	public ProgressReporter progress() {
		return progress;
	}

	@Override
	public CancellationSource cancellation() {
		return cancellation;
	}

	@Override
	public void log(LogLevel level, String logger, Object data) {
		LogLevel lowest = lowestLogLevel();
		if (lowest != null && level.compareTo(lowest) >= 0) {
			sink.send(JsonRpcMessages.logMessage(level, logger, data));
		}
	}

	private LogLevel lowestLogLevel() {
		if (meta != null) {
			return meta.logLevel();
		}
		return session == null ? null : session.logLevel();
	}

	private static final class ProgressNotifier implements ProgressReporter {

		private final JsonNode token;
		private final MessageSink sink;
		private double last = Double.NEGATIVE_INFINITY;

		private ProgressNotifier(JsonNode token, MessageSink sink) {
			this.token = token;
			this.sink = sink;
		}

		@Override
		public synchronized void report(double progress, Double total, String message) {
			if (progress > last && progress < Double.POSITIVE_INFINITY) {
				last = progress;
				sink.send(JsonRpcMessages.progress(token, progress, total, message));
			}
		}
	}
}
