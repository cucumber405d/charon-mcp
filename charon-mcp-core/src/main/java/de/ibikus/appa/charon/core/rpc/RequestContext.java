package de.ibikus.appa.charon.core.rpc;

import java.security.Principal;
import java.util.Optional;

import de.ibikus.appa.charon.api.caller.Caller;
import de.ibikus.appa.charon.api.tool.CancellationToken;
import de.ibikus.appa.charon.api.tool.LogLevel;
import de.ibikus.appa.charon.api.tool.ProgressReporter;
import de.ibikus.appa.charon.api.tool.ToolContext;
import de.ibikus.appa.charon.core.session.CancellationSource;
import de.ibikus.appa.charon.core.session.McpSession;
import de.ibikus.appa.charon.core.session.MessageSink;
import tools.jackson.databind.JsonNode;

/** What is known about a message besides its content: the caller, the session and the way back to the client. */
public final class RequestContext implements ToolContext {

	private final Caller caller;
	private final McpSession session;
	private final MessageSink sink;
	private final ProgressReporter progress;
	private final CancellationSource cancellation;

	private RequestContext(Caller caller, McpSession session, MessageSink sink, ProgressReporter progress,
			CancellationSource cancellation) {
		this.caller = caller;
		this.session = session;
		this.sink = sink;
		this.progress = progress;
		this.cancellation = cancellation;
	}

	/**
	 * @param session {@code null} for {@code initialize}
	 */
	public static RequestContext of(Caller caller, McpSession session, MessageSink sink) {
		return new RequestContext(caller, session, sink, (progress, total, message) -> {
		}, new CancellationSource());
	}

	/** Without authentication and session. */
	public static RequestContext anonymous() {
		return of(Caller.UNRESTRICTED, null, MessageSink.NONE);
	}

	/** @param progressToken {@code null} if the client wants no progress */
	RequestContext forRequest(JsonNode progressToken, CancellationSource source) {
		return new RequestContext(caller, session, sink,
				progressToken == null ? progress : new ProgressNotifier(progressToken, sink), source);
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
	public CancellationToken cancellation() {
		return cancellation;
	}

	@Override
	public void log(LogLevel level, String logger, Object data) {
		if (session != null && level.compareTo(session.logLevel()) >= 0) {
			sink.send(JsonRpcMessages.logMessage(level, logger, data));
		}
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
